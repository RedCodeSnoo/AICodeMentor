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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("JAVASCRIPT")
public class JavaScriptRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(JavaScriptRunner.class);
  private static final int TIMEOUT_SEC = 5;
  private final ObjectMapper mapper = new ObjectMapper();

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);

    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test à exécuter.", List.of());
    }

    logger.info("⚡ Exécution JavaScript : {} tests reçus", tests.size());
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_js_");
      return processExecution(tempDir, studentCode, tests);
    } catch (Exception e) {
      logger.error("💥 Erreur système JS : {}", e.getMessage());
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur technique (" + e.getMessage() + ")", List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = prepareFullScript(code, tests);
    Path scriptPath = dir.resolve("solution.js");
    Files.writeString(scriptPath, generated.content(), StandardCharsets.UTF_8);

    File logFile = dir.resolve("run.log").toFile();
    ProcessBuilder pb = new ProcessBuilder("node", scriptPath.getFileName().toString());
    pb.directory(dir.toFile());
    pb.redirectErrorStream(true);
    pb.redirectOutput(logFile);

    Process process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie ?).", List.of());
    }

    String output = Files.readString(logFile.toPath(), StandardCharsets.UTF_8);

    if (!output.contains("###RESULT_START###")) {
      long studentLines = code.lines().count();
      return new SubmissionResultDTO(false, "RUNTIME_ERROR", "Erreur d'exécution JS :\n" + cleanJsError(output, generated.lineOffset(), studentLines), List.of());
    }

    return parseOutput(output, tests);
  }

  private GeneratedScript prepareFullScript(String code, List<TestCase> tests) {
    StringBuilder sb = new StringBuilder();
    sb.append("const assert = require('assert');\n");
    sb.append("const results = [];\n\n");

    sb.append("// --- STUDENT CODE ---\n");
    int offset = 4;

    sb.append(code).append("\n\n");

    sb.append("// --- TESTS ---\n");
    tests.forEach(t -> sb.append(t.getJunitCode()).append("\n"));

    sb.append("\n// --- CUSTOM RUNNER ---\n");
    sb.append("function runTest(name, fn) {\n");
    sb.append("  try {\n");
    sb.append("    fn();\n");
    sb.append("    results.push({ name: name, passed: true, msg: 'OK' });\n");
    sb.append("  } catch (e) {\n");
    sb.append("    let msg = e.message;\n");
    sb.append("    if (e.code === 'ERR_ASSERTION' || e.operator) {\n");
    sb.append("       msg = `Attendu: ${JSON.stringify(e.expected)}, Reçu: ${JSON.stringify(e.actual)}`;\n");
    sb.append("    }\n");
    sb.append("    results.push({ name: name, passed: false, msg: msg });\n");
    sb.append("  }\n");
    sb.append("}\n\n");

    for (TestCase test : tests) {
      String testName = extractTestMethodName(test.getJunitCode());
      if (!"unknown".equals(testName)) {
        sb.append("if (typeof ").append(testName).append(" === 'function') {\n");
        sb.append("    runTest('").append(testName).append("', ").append(testName).append(");\n");
        sb.append("} else {\n");
        sb.append("    results.push({ name: '").append(testName).append("', passed: false, msg: 'Fonction introuvable (Erreur nommage)' });\n");
        sb.append("}\n");
      }
    }

    sb.append("console.log('###RESULT_START###');\n");
    sb.append("console.log(JSON.stringify(results));\n");
    sb.append("console.log('###RESULT_END###');\n");

    return new GeneratedScript(sb.toString(), offset);
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    try {
      int start = out.indexOf("###RESULT_START###");
      int end = out.indexOf("###RESULT_END###");
      if (start == -1 || end == -1) {
        return new SubmissionResultDTO(false, "ERROR", "Erreur inattendue :\n" + out, List.of());
      }

      String json = out.substring(start + 18, end).trim();
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(json, type);

      return mapResults(results, tests);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "PARSE_ERROR", "Erreur lecture résultats JS : " + e.getMessage(), List.of());
    }
  }

  private SubmissionResultDTO mapResults(List<RawResult> rawResults, List<TestCase> tests) {
    Map<String, TestCase> testMap = tests.stream()
      .collect(Collectors.toMap(
        t -> extractTestMethodName(t.getJunitCode()),
        t -> t,
        (existing, replacement) -> existing
      ));

    List<TestResultDTO> dtos = rawResults.stream().map(r -> {
      TestCase tc = testMap.get(r.name());
      String code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      Long id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    boolean success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Certains tests ont échoué.", dtos);
  }

  private String extractTestMethodName(String jsCode) {
    if (jsCode == null) return "unknown";
    var matcher = Pattern.compile("function\\s+([a-zA-Z0-9_]+)\\s*\\(").matcher(jsCode);
    return matcher.find() ? matcher.group(1) : "unknown";
  }

  private String cleanJsError(String output, int offset, long maxLines) {
    var sb = new StringBuilder();
    // Regex pour capturer le chemin et la ligne : C:\...\solution.js:42
    var p = Pattern.compile("(?:.*)solution\\.js:(\\d+)");

    output.lines().forEach(line -> {
      if (line.contains("at ") || line.contains("Module.") || line.contains("node:") || line.contains("Node.js v")) return;

      var m = p.matcher(line);
      if (m.find()) {
        try {
          int lineNum = Integer.parseInt(m.group(1)) - offset;

          if (lineNum > maxLines) {
            line = line.replaceAll("(?:.*)solution\\.js:\\d+", "Fin du fichier (Ligne " + maxLines + ")");
            sb.append("⚠️ Il manque probablement une accolade '}' à la fin de votre code.\n");
          } else if (lineNum > 0) {
            line = line.replaceAll("(?:.*)solution\\.js:\\d+", "Ligne " + lineNum);
          } else {
            line = line.replaceAll("(?:.*)solution\\.js:\\d+", "Préambule");
          }
        } catch (Exception ignored) {}
      }
      sb.append(line).append("\n");
    });
    return sb.toString().trim();
  }

  private void deleteDirectory(Path path) {
    if (path == null || !Files.exists(path)) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
    } catch (IOException e) {
      logger.warn("Erreur nettoyage : " + e.getMessage());
    }
  }

  private record RawResult(String name, boolean passed, String msg) {}
  private record GeneratedScript(String content, int lineOffset) {}
}