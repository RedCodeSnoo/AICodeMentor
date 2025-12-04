package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.engine.discovery.DiscoverySelectors;

import javax.tools.*;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

@ApplicationScoped
public class TestExecutionServiceImpl implements TestExecutionService {

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    String className = "Exercise_" + System.nanoTime(); // Nom unique

    try {
      // 1. Récupérer les tests
      List<TestCase> dbTestCases = exercise.getTestCases();
      if (dbTestCases == null || dbTestCases.isEmpty()) {
        return new SubmissionResultDTO(false, "ERROR", "Aucun test configuré.", List.of());
      }

      // 2. Assembler le code
      String fullSource = assembleSource(className, studentCode, dbTestCases);

      System.out.println("================ CODE GÉNÉRÉ (DÉBUT) ================");
      System.out.println(fullSource);
      System.out.println("================ CODE GÉNÉRÉ (FIN)   ================");

      // 3. Compiler
      Class<?> compiledClass = compileInMemory(className, fullSource);

      // 4. Exécuter
      return runJUnitTests(compiledClass, dbTestCases);

    } catch (CompilationException e) {
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", e.getMessage(), List.of());
    } catch (Exception e) {
      e.printStackTrace();
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur système: " + e.getMessage(), List.of());
    }
  }

  // --- LOGIQUE INTERNE ---

  private String assembleSource(String className, String studentCode, List<TestCase> tests) {
    StringBuilder sb = new StringBuilder();
    List<String> imports = new ArrayList<>();
    StringBuilder studentBody = new StringBuilder();

    extractImports(studentCode, imports, studentBody);

    sb.append("package fr.uge.aicodementor.dynamic;\n\n");
    // Imports obligatoires
    sb.append("import java.util.*;\n");
    sb.append("import java.util.stream.*;\n");
    sb.append("import java.util.function.*;\n");
    sb.append("import org.junit.jupiter.api.*;\n");
    sb.append("import static org.junit.jupiter.api.Assertions.*;\n");

    // Imports de l'étudiant (sans doublons)
    imports.stream().distinct().forEach(i -> sb.append(i).append("\n"));

    sb.append("\npublic class ").append(className).append(" {\n\n");

    sb.append("// --- STUDENT CODE ---\n");
    sb.append(studentBody).append("\n\n");

    sb.append("// --- TESTS ---\n");
    for (TestCase tc : tests) {
      sb.append(tc.getJunitCode()).append("\n\n");
    }

    sb.append("}\n");
    return sb.toString();
  }

  private void extractImports(String code, List<String> imports, StringBuilder body) {
    code.lines().forEach(line -> {
      String trimmed = line.trim();
      if (trimmed.startsWith("import ") && trimmed.endsWith(";")) {
        imports.add(line);
      } else if (!trimmed.startsWith("package ")) {
        body.append(line).append("\n");
      }
    });
  }

  private Class<?> compileInMemory(String className, String sourceCode) throws CompilationException {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();

    // Configuration du classpath actuel pour le compilateur
    List<String> options = new ArrayList<>();
    options.add("-classpath");
    options.add(System.getProperty("java.class.path"));

    // FileManager custom qui écrit dans la RAM
    InMemoryFileManager fileManager = new InMemoryFileManager(compiler.getStandardFileManager(null, null, null));
    List<JavaFileObject> sourceFiles = Collections.singletonList(new InMemorySourceFile(className, sourceCode));

    JavaCompiler.CompilationTask task = compiler.getTask(
      null, fileManager, diagnostics, options, null, sourceFiles
    );

    boolean success = task.call();

    if (!success) {
      String errorMsg = diagnostics.getDiagnostics().stream()
        .map(d -> "Line " + d.getLineNumber() + ": " + d.getMessage(Locale.ENGLISH))
        .collect(Collectors.joining("\n"));
      throw new CompilationException(errorMsg);
    }

    try {
      return fileManager.getClassLoader(null).loadClass("fr.uge.aicodementor.dynamic." + className);
    } catch (ClassNotFoundException e) {
      throw new CompilationException("Classe compilée introuvable: " + e.getMessage());
    }
  }

  private SubmissionResultDTO runJUnitTests(Class<?> testClass, List<TestCase> dbTestCases) {
    var launcher = LauncherFactory.create();
    var listener = new SummaryGeneratingListener();

    launcher.registerTestExecutionListeners(listener);
    launcher.execute(LauncherDiscoveryRequestBuilder.request()
      .selectors(DiscoverySelectors.selectClass(testClass))
      .build());

    var summary = listener.getSummary();
    boolean success = summary.getTestsFailedCount() == 0 && summary.getTestsFoundCount() > 0;

    // Mapping simple : Si succès global, on met tout vert. Sinon rouge global.
    // (Pour faire mieux, il faudrait parser les résultats un par un via un TestExecutionListener custom)
    List<SubmissionResultDTO.TestResultDTO> detailedResults = new ArrayList<>();

    if (success) {
      // Tout est vert, on renvoie la liste des cas de tests validés
      detailedResults = dbTestCases.stream()
        .map(tc -> new SubmissionResultDTO.TestResultDTO(
          tc.getId(), "Test", true, "Passed", null
        ))
        .collect(Collectors.toList());
    } else {
      // Échec global
      detailedResults.add(new SubmissionResultDTO.TestResultDTO(
        null, "Execution", false,
        "Echecs: " + summary.getTestsFailedCount() + " sur " + summary.getTestsFoundCount(), null
      ));
    }

    return new SubmissionResultDTO(
      success,
      success ? "SUCCESS" : "FAILURE",
      success ? "Compilation et tests réussis." : "Certains tests ont échoué.",
      detailedResults
    );
  }

  // --- CLASSES INTERNES POUR LA COMPILATION EN MEMOIRE ---

  static class CompilationException extends Exception {
    public CompilationException(String msg) { super(msg); }
  }

  static class InMemorySourceFile extends SimpleJavaFileObject {
    final String code;
    InMemorySourceFile(String name, String code) {
      super(URI.create("string:///fr/uge/aicodementor/dynamic/" + name + Kind.SOURCE.extension), Kind.SOURCE);
      this.code = code;
    }
    @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) { return code; }
  }

  static class InMemoryFileManager extends ForwardingJavaFileManager<StandardJavaFileManager> {
    private final Map<String, ByteArrayOutputStreamJavaFileObject> outputFiles = new HashMap<>();

    protected InMemoryFileManager(StandardJavaFileManager fileManager) {
      super(fileManager);
    }

    @Override
    public JavaFileObject getJavaFileForOutput(Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
      var file = new ByteArrayOutputStreamJavaFileObject(className, kind);
      outputFiles.put(className, file);
      return file;
    }

    @Override
    public ClassLoader getClassLoader(Location location) {
      return new ClassLoader() {
        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
          var file = outputFiles.get(name);
          if (file != null) {
            byte[] bytes = file.getBytes();
            return defineClass(name, bytes, 0, bytes.length);
          }
          return super.findClass(name);
        }
      };
    }
  }

  static class ByteArrayOutputStreamJavaFileObject extends SimpleJavaFileObject {
    private final ByteArrayOutputStream bos = new ByteArrayOutputStream();

    ByteArrayOutputStreamJavaFileObject(String name, Kind kind) {
      super(URI.create("string:///" + name.replace('.', '/') + kind.extension), kind);
    }

    @Override public OutputStream openOutputStream() { return bos; }
    public byte[] getBytes() { return bos.toByteArray(); }
  }
}