package fr.uge.aicodementor.service.runner;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("JAVA")
@SuppressWarnings("unused") // Justification: Classe injectée via CDI.
public class JavaRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(JavaRunner.class);
  private static final String RUNNER_CLASS = "ExerciseRunner";
  private static final long TIMEOUT_SEC = 10;

  private static final Pattern ERROR_PATTERN = Pattern.compile("(?m)^.*?ExerciseRunner\\.java:(\\d+):");
  private static final Pattern METHOD_PATTERN = Pattern.compile("void\\s+(\\w+)\\s*\\(");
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
  // CORRECTION MAJEURE ICI : .replace("\\r", "") ajouté !
  private static final String MAIN_METHOD_TEMPLATE = """
          public static void main(String[] args) {%n\
            java.io.PrintStream originalOut = System.out;%n\
            try {%n\
                Launcher launcher = LauncherFactory.create();%n\
                LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()%n\
                    .selectors(DiscoverySelectors.selectClass(%s.class))%n\
                    .build();%n\
                final List<String> jsonResults = new ArrayList<>();%n\
                launcher.registerTestExecutionListeners(new TestExecutionListener() {%n\
                    public void executionFinished(TestIdentifier id, TestExecutionResult res) {%n\
                        if (id.isTest()) {%n\
                            String name = id.getDisplayName().replace("()", "");%n\
                            boolean passed = res.getStatus() == TestExecutionResult.Status.SUCCESSFUL;%n\
                            String msg = passed ? "OK" : (res.getThrowable().isPresent() ? res.getThrowable().get().getMessage() : "Erreur");%n\
                            if(msg == null) msg = "Erreur null";%n\
                            String safeMsg = msg.replace("\\"", "\\\\\\"").replace("\\n", " ").replace("\\r", "");%n\
                            jsonResults.add(String.format("{\\"name\\":\\"%%s\\", \\"passed\\":%%b, \\"msg\\":\\"%%s\\"}", name, passed, safeMsg));%n\
                        }%n\
                    }%n\
                });%n\
                launcher.execute(request);%n\
                originalOut.println("###RESULT_START###");%n\
                originalOut.println("[");%n\
                originalOut.println(String.join(",", jsonResults));%n\
                originalOut.println("]");%n\
                originalOut.println("###RESULT_END###");%n\
            } catch (Exception e) {%n\
                e.printStackTrace(originalOut);%n\
                System.exit(1);%n\
            }%n\
          }%n""";
  private final ObjectMapper mapper = new ObjectMapper();

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);
    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test à exécuter.", List.of());
    }
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_exec_java_");
      return processExecution(tempDir, studentCode, tests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SubmissionResultDTO(false, "INTERRUPTED", "Exécution interrompue.", List.of());
    } catch (IOException e) {
      logger.error("Erreur I/O Java", e);
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur système : " + e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = generateSource(code, tests);
    var sourcePath = dir.resolve(RUNNER_CLASS + ".java");
    Files.writeString(sourcePath, generated.content(), StandardCharsets.UTF_8);

    var compileError = compileProject(dir, sourcePath, generated.lineOffset());
    if (compileError != null) return compileError;

    var output = runProject(dir);
    if ("TIMEOUT_HAPPENED".equals(output)) {
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie ?).", List.of());
    }
    return parseOutput(output, tests);
  }

  private SubmissionResultDTO compileProject(Path dir, Path source, int offset) throws IOException, InterruptedException {
    var log = dir.resolve("compile.log").toFile();
    var pb = new ProcessBuilder("javac", "-cp", System.getProperty("java.class.path"), source.toString());
    pb.redirectErrorStream(true);
    pb.redirectOutput(log);

    var process = pb.start();
    if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
      var msg = Files.readString(log.toPath(), StandardCharsets.UTF_8);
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

    var process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return "TIMEOUT_HAPPENED";
    }
    return Files.readString(log.toPath(), StandardCharsets.UTF_8);
  }

  private GeneratedSource generateSource(String code, List<TestCase> tests) {
    var sb = new StringBuilder();
    collectImports(code, tests).forEach(i -> sb.append(i).append("\n"));

    sb.append("\npublic class ").append(RUNNER_CLASS).append(" {\n");
    var offset = (int) sb.toString().lines().count();

    appendBody(sb, code);
    sb.append("\n// --- TESTS ---\n");
    tests.forEach(t -> appendBody(sb, t.getJunitCode()));

    sb.append(MAIN_METHOD_TEMPLATE.formatted(RUNNER_CLASS));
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
    var matcher = ERROR_PATTERN.matcher(raw);
    var sb = new StringBuilder();
    while (matcher.find()) {
      try {
        var line = Integer.parseInt(matcher.group(1)) - offset;
        matcher.appendReplacement(sb, "Ligne " + (line > 0 ? line : "Imports") + " :");
      } catch (NumberFormatException e) {
        matcher.appendReplacement(sb, matcher.group(0));
      }
    }
    return matcher.appendTail(sb).toString();
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    try {
      var json = extractJson(out);
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(json, type);
      return mapResults(results, tests);
    } catch (JsonProcessingException e) {
      return new SubmissionResultDTO(false, "PARSE_ERROR", "Erreur JSON résultats: " + e.getMessage(), List.of());
    } catch (IllegalArgumentException e) {
      return new SubmissionResultDTO(false, "CRASH", "Crash inattendu ou sortie corrompue.\n" + out, List.of());
    }
  }

  private String extractJson(String out) {
    var start = out.indexOf("###RESULT_START###");
    var end = out.indexOf("###RESULT_END###");
    if (start == -1 || end == -1) throw new IllegalArgumentException("Balises de résultats introuvables");
    return out.substring(start + 18, end).trim();
  }

  private SubmissionResultDTO mapResults(List<RawResult> raw, List<TestCase> tests) {
    var map = createTestMap(tests);
    var dtos = raw.stream().map(r -> {
      var tc = map.get(r.name());
      var code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      var id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    var success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Echec.", dtos);
  }

  private Map<String, TestCase> createTestMap(List<TestCase> tests) {
    return tests.stream()
            .filter(t -> extractMethodName(t.getJunitCode()) != null)
            .collect(Collectors.toMap(t -> extractMethodName(t.getJunitCode()), t -> t, (e, _) -> e));
  }

  private String extractMethodName(String code) {
    if (code == null) return null;
    var m = METHOD_PATTERN.matcher(code);
    return m.find() ? m.group(1) : null;
  }

  private void deleteDirectory(Path path) {
    if (path == null) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(f -> {
        if (!f.delete()) {
          logger.debug("Impossible de supprimer le fichier temporaire : {}", f);
        }
      });
    } catch (IOException ignored) {
    }
  }

  private record GeneratedSource(String content, int lineOffset) {
  }

  private record RawResult(String name, boolean passed, String msg) {
  }
}