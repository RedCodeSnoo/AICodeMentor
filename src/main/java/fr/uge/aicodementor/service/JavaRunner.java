package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO.TestResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("JAVA")
public class JavaRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(JavaRunner.class);
  private static final String RUNNER_CLASS = "ExerciseRunner";
  private static final long TIMEOUT_SEC = 10;
  private final ObjectMapper mapper = new ObjectMapper();

  private static final List<String> DEFAULT_IMPORTS = List.of(
    "import java.util.*;", "import java.util.stream.*;", "import java.util.function.*;",
    "import java.util.regex.*;", "import java.math.*;", "import java.io.*;",
    "import java.time.*;", "import java.lang.reflect.*;", "import static java.lang.Math.*;",
    "import static java.util.Objects.*;", "import static java.util.Arrays.*;",
    "import static java.util.Collections.*;", "import org.junit.jupiter.api.*;",
    "import static org.junit.jupiter.api.Assertions.*;", "import org.junit.platform.launcher.*;",
    "import org.junit.platform.launcher.core.*;", "import org.junit.platform.engine.discovery.*;",
    "import org.junit.platform.engine.*;"
  );

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);
    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test à exécuter.", List.of());
    }
    logger.info("🧪 Exécution de code Java : {} tests reçus", tests.size());
    var tempDir = (Path) null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_exec_java_");
      return processExecution(tempDir, studentCode, tests);
    } catch (Exception e) {
      logger.error("💥 Erreur système lors de l'exécution : {}", e.getMessage());
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur système : " + e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = generateSource(code, tests);
    var sourcePath = dir.resolve(RUNNER_CLASS + ".java");
    Files.writeString(sourcePath, generated.content());

    var compileError = compileProject(dir, sourcePath, generated.lineOffset());
    if (compileError != null) return compileError;

    var output = runProject(dir);
    return parseOutput(output, tests);
  }

  private SubmissionResultDTO compileProject(Path dir, Path source, int offset) throws IOException, InterruptedException {
    var log = dir.resolve("compile.log").toFile();
    var pb = new ProcessBuilder("javac", "-cp", System.getProperty("java.class.path"), source.toString());
    pb.redirectErrorStream(true);
    pb.redirectOutput(log);

    var process = pb.start();
    if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
      logger.warn("❌ Échec de la compilation");
      var msg = Files.readString(log.toPath());
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", cleanLog(msg, offset), List.of());
    }
    return null;
  }

  private String runProject(Path dir) throws IOException, InterruptedException {
    var log = dir.resolve("run.log").toFile();
    var cp = System.getProperty("java.class.path") + File.pathSeparator + dir;
    var pb = new ProcessBuilder("java", "-cp", cp, RUNNER_CLASS);
    pb.redirectErrorStream(true);
    pb.redirectOutput(log);

    logger.info("🏃 Lancement des tests JUnit...");
    var process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      logger.error("⏱️ Timeout détecté après {}s", TIMEOUT_SEC);
      process.destroyForcibly();
      return "TIMEOUT_HAPPENED";
    }
    return Files.readString(log.toPath());
  }

  private GeneratedSource generateSource(String code, List<TestCase> tests) {
    var imports = collectImports(code, tests);
    var sb = new StringBuilder();
    imports.forEach(i -> sb.append(i).append("\n"));

    sb.append("\npublic class ").append(RUNNER_CLASS).append(" {\n");
    var offset = (int) sb.toString().lines().count();

    appendBody(sb, code);
    sb.append("\n// --- TESTS ---\n");
    tests.forEach(t -> appendBody(sb, t.getJunitCode()));

    sb.append(getMainMethodCode());
    sb.append("}\n");
    return new GeneratedSource(sb.toString(), offset);
  }

  private Set<String> collectImports(String code, List<TestCase> tests) {
    var imports = new LinkedHashSet<>(DEFAULT_IMPORTS);
    extractImports(code, imports);
    tests.forEach(t -> extractImports(t.getJunitCode(), imports));
    return imports;
  }

  private void extractImports(String source, Set<String> target) {
    if (source == null) return;
    source.lines().map(String::trim)
      .filter(l -> l.startsWith("import ") && l.endsWith(";"))
      .forEach(target::add);
  }

  private void appendBody(StringBuilder sb, String source) {
    if (source == null) return;
    source.lines()
      .filter(l -> !l.trim().startsWith("package ") && !l.trim().startsWith("import "))
      .forEach(l -> sb.append(l).append("\n"));
  }

  private String cleanLog(String raw, int offset) {
    if (raw == null) return "";
    var matcher = Pattern.compile("(?m)^.*?ExerciseRunner\\.java:(\\d+):").matcher(raw);
    var sb = new StringBuilder();
    while (matcher.find()) {
      try {
        int line = Integer.parseInt(matcher.group(1)) - offset;
        matcher.appendReplacement(sb, "Ligne " + (line > 0 ? line : "Imports") + " :");
      } catch (NumberFormatException e) {
        matcher.appendReplacement(sb, matcher.group(0));
      }
    }
    return matcher.appendTail(sb).toString();
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    if ("TIMEOUT_HAPPENED".equals(out)) {
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie ?).", List.of());
    }
    try {
      var json = extractJson(out);
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(json, type);
      return mapResults(results, tests);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "CRASH", "Crash inattendu (Sortie vide ou corrompue).\nSortie brute:\n" + out, List.of());
    }
  }

  private String extractJson(String out) throws IOException {
    int start = out.indexOf("###RESULT_START###");
    int end = out.indexOf("###RESULT_END###");
    if (start == -1 || end == -1) throw new IOException("Balises introuvables");
    return out.substring(start + 18, end).trim();
  }

  private SubmissionResultDTO mapResults(List<RawResult> raw, List<TestCase> tests) {
    var map = createTestMap(tests);
    var dtos = raw.stream().map(r -> {
      var tc = map.get(r.name());
      var code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      return new TestResultDTO(tc != null ? tc.getId() : null, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    boolean success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Echec.", dtos);
  }

  private Map<String, TestCase> createTestMap(List<TestCase> tests) {
    return tests.stream()
      .filter(t -> extractMethodName(t.getJunitCode()) != null)
      .collect(Collectors.toMap(
        t -> extractMethodName(t.getJunitCode()),
        t -> t,
        (existing, replacement) -> existing
      ));
  }

  private String extractMethodName(String code) {
    if (code == null) return null;
    var m = Pattern.compile("void\\s+(\\w+)\\s*\\(").matcher(code);
    return m.find() ? m.group(1) : null;
  }

  private void deleteDirectory(Path path) {
    if (path == null || !Files.exists(path)) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(f -> {
        if (!f.delete()) logger.debug("Fichier non supprimé : {}", f);
      });
    } catch (IOException e) {
      logger.warn("Erreur nettoyage : " + e.getMessage());
    }
  }

  private record GeneratedSource(String content, int lineOffset) {
  }

  private record RawResult(String name, boolean passed, String msg) {
  }

  private String getMainMethodCode() {
    return """
        public static void main(String[] args) {
          // CORRECTION : On capture le vrai stdout tout de suite
          java.io.PrintStream originalOut = System.out;
          try {
              Launcher launcher = LauncherFactory.create();
              LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                  .selectors(DiscoverySelectors.selectClass(%s.class))
                  .build();
              final List<String> jsonResults = new ArrayList<>();
              launcher.registerTestExecutionListeners(new TestExecutionListener() {
                  public void executionFinished(TestIdentifier id, TestExecutionResult res) {
                      if (id.isTest()) {
                          String name = id.getDisplayName().replace("()", "");
                          boolean passed = res.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
                          String msg = passed ? "OK" : (res.getThrowable().isPresent() ? res.getThrowable().get().getMessage() : "Erreur");
                          if(msg == null) msg = "Erreur null";
                          
                          // Nettoyage du message JSON pour éviter de casser la structure
                          String safeMsg = msg.replace("\\"", "\\\\\\"").replace("\\n", " ");
                          
                          jsonResults.add(String.format("{\\"name\\":\\"%%s\\", \\"passed\\":%%b, \\"msg\\":\\"%%s\\"}",
                              name, passed, safeMsg));
                      }
                  }
              });
              launcher.execute(request);
              
              // UTILISATION DU VRAI STDOUT (originalOut) POUR LE RAPPORT
              originalOut.println("###RESULT_START###");
              originalOut.println("[");
              originalOut.println(String.join(",", jsonResults));
              originalOut.println("]");
              originalOut.println("###RESULT_END###");
          } catch (Exception e) {
              e.printStackTrace(originalOut);
              System.exit(1);
          }
        }
      """.formatted(RUNNER_CLASS);
  }
}