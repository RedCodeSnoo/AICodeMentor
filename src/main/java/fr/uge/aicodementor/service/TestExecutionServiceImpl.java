package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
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
    String className = "Exercise_" + System.nanoTime();

    try {
      List<TestCase> dbTestCases = exercise.getTestCases();
      if (dbTestCases == null || dbTestCases.isEmpty()) {
        return new SubmissionResultDTO(false, "ERROR", "Aucun test configuré.", List.of());
      }

      String fullSource = assembleSource(className, studentCode, dbTestCases);

      // Debug
      System.out.println("================ CODE SOURCE ================");
      System.out.println(fullSource);
      System.out.println("=============================================");

      Class<?> compiledClass = compileInMemory(className, fullSource);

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
    sb.append("import java.util.*;\n");
    sb.append("import java.util.stream.*;\n");
    sb.append("import java.util.function.*;\n");
    sb.append("import org.junit.jupiter.api.*;\n");
    sb.append("import static org.junit.jupiter.api.Assertions.*;\n");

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
    List<String> options = new ArrayList<>();
    options.add("-classpath");
    options.add(System.getProperty("java.class.path"));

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

  // ==================================================================================
  // === RUNNER JUNIT (Adapté pour les Records) ===
  // ==================================================================================
  private SubmissionResultDTO runJUnitTests(Class<?> testClass, List<TestCase> dbTestCases) {
    var launcher = LauncherFactory.create();

    // Liste des résultats
    List<SubmissionResultDTO.TestResultDTO> detailedResults = new ArrayList<>();

    // Listener personnalisé
    TestExecutionListener listener = new TestExecutionListener() {
      @Override
      public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult testExecutionResult) {
        if (testIdentifier.isTest()) {

          String methodName = testIdentifier.getDisplayName().replace("()", "");

          // 1. Récupération ID
          TestCase matchedTestCase = dbTestCases.stream()
            .filter(tc -> tc.getJunitCode().contains(methodName))
            .findFirst()
            .orElse(null);

          Long testId = matchedTestCase != null ? matchedTestCase.getId() : null;
          String hint = "Indice : en cours de développement";

          // --- LOGIQUE DE VISIBILITÉ ---
          String codeToSend = null;
          if (matchedTestCase != null && matchedTestCase.isVisible()) {
            codeToSend = matchedTestCase.getJunitCode();
          }
          // -----------------------------

          // 2. Analyse résultat
          boolean passed = testExecutionResult.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
          String message = null;

          if (!passed) {
            Throwable error = testExecutionResult.getThrowable().orElse(null);
            message = error != null ? error.getMessage() : "Erreur inconnue";
            if (message == null) message = error.getClass().getSimpleName();
          } else {
            message = "Test validé avec succès.";
          }

          // 3. Ajout au record (N'oublie pas d'ajouter codeToSend à la fin !)
          detailedResults.add(new SubmissionResultDTO.TestResultDTO(
            testId,
            methodName,
            passed,
            message,
            hint,
            codeToSend
          ));
        }
      }
    };

    launcher.registerTestExecutionListeners(listener);
    launcher.execute(LauncherDiscoveryRequestBuilder.request()
      .selectors(DiscoverySelectors.selectClass(testClass))
      .build());

    // --- CORRECTION ICI POUR LES RECORDS (.passed() au lieu de .isPassed()) ---
    boolean globalSuccess = !detailedResults.isEmpty() &&
      detailedResults.stream().allMatch(SubmissionResultDTO.TestResultDTO::passed);

    String feedback = globalSuccess
      ? "Tous les tests sont validés. Bravo !"
      : "Certains tests ont échoué (" + detailedResults.stream().filter(r -> !r.passed()).count() + "/" + detailedResults.size() + ")";

    return new SubmissionResultDTO(
      globalSuccess,
      globalSuccess ? "SUCCESS" : "FAILED",
      feedback,
      detailedResults
    );
  }

  // --- CLASSES INTERNES ---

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