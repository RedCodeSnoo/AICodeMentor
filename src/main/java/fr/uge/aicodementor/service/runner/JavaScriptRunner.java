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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("JAVASCRIPT")
@SuppressWarnings("unused") // Justification: Classe injectée via CDI.
public class JavaScriptRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(JavaScriptRunner.class);
  private static final int TIMEOUT_SEC = 5;

  private static final Pattern JS_ERROR_PATTERN = Pattern.compile(".*solution\\.js:(\\d+)");
  private static final Pattern FUNC_NAME_PATTERN = Pattern.compile("function\\s+([a-zA-Z0-9_]+)\\s*\\(");
  private static final String JS_HARNESS_TEMPLATE = """
          
          // --- CUSTOM RUNNER ---
          function runTest(name, fn) {
            try {
              fn();
              results.push({ name: name, passed: true, msg: 'OK' });
            } catch (e) {
              let msg = e.message;
              if (e.code === 'ERR_ASSERTION' || e.operator) {
                 msg = `Attendu: ${JSON.stringify(e.expected)}, Reçu: ${JSON.stringify(e.actual)}`;
              }
              results.push({ name: name, passed: false, msg: msg });
            }
          }
          """;
  // FIX: %n\ pour le formatage propre
  private static final String JS_TEST_CALL_TEMPLATE = """
          if (typeof %s === 'function') {%n\
              runTest('%s', %s);%n\
          } else {%n\
              results.push({ name: '%s', passed: false, msg: 'Fonction introuvable' });%n\
          }%n\
          """;
  private static final String JS_FOOTER = """
          console.log('###RESULT_START###');
          console.log(JSON.stringify(results));
          console.log('###RESULT_END###');
          """;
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
      tempDir = Files.createTempDirectory("aicodementor_js_");
      return processExecution(tempDir, studentCode, tests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SubmissionResultDTO(false, "INTERRUPTED", "Exécution interrompue.", List.of());
    } catch (IOException e) {
      logger.error("Erreur système JS", e);
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur technique: " + e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = prepareFullScript(code, tests);
    var scriptPath = dir.resolve("solution.js");
    Files.writeString(scriptPath, generated.content(), StandardCharsets.UTF_8);

    return runNodeProcess(dir, scriptPath, tests, generated.lineOffset(), code.lines().count());
  }

  private SubmissionResultDTO runNodeProcess(Path dir, Path script, List<TestCase> tests, int offset, long studentLines) throws IOException, InterruptedException {
    Objects.requireNonNull(dir);
    var log = dir.resolve("run.log").toFile();
    // FIX NP_NULL: SpotBugs craint que getFileName() soit null. requireNonNull le sécurise.
    var pb = new ProcessBuilder("node", Objects.requireNonNull(script.getFileName()).toString());
    pb.directory(dir.toFile());
    pb.redirectErrorStream(true);
    pb.redirectOutput(log);

    var process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie ?).", List.of());
    }

    if (!log.exists()) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Pas de log de sortie JS.", List.of());
    }

    var output = Files.readString(log.toPath(), StandardCharsets.UTF_8);
    if (!output.contains("###RESULT_START###")) {
      var cleanMsg = cleanJsError(output, offset, studentLines);
      return new SubmissionResultDTO(false, "RUNTIME_ERROR", "Erreur d'exécution JS :\n" + cleanMsg, List.of());
    }
    return parseOutput(output, tests);
  }

  private GeneratedScript prepareFullScript(String code, List<TestCase> tests) {
    var sb = new StringBuilder();
    sb.append("const assert = require('assert');\nconst results = [];\n\n");
    sb.append("// --- STUDENT CODE ---\n");

    var offset = 4;

    sb.append(code).append("\n\n");
    sb.append("// --- TESTS ---\n");
    tests.forEach(t -> sb.append(t.getJunitCode()).append("\n"));

    sb.append(JS_HARNESS_TEMPLATE);

    tests.stream()
            .map(t -> extractTestMethodName(t.getJunitCode()))
            .filter(name -> !"unknown".equals(name))
            // FIX VA_FORMAT_STRING: %n utilisé dans la template clean
            .forEach(name -> sb.append(String.format(JS_TEST_CALL_TEMPLATE, name, name, name, name)));
    sb.append(JS_FOOTER);
    return new GeneratedScript(sb.toString(), offset);
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    try {
      var json = extractJson(out);
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(json, type);
      return mapResults(results, tests);
    } catch (JsonProcessingException | IllegalArgumentException e) {
      return new SubmissionResultDTO(false, "PARSE_ERROR", "Erreur lecture résultats JS : " + e.getMessage(), List.of());
    }
  }

  private String extractJson(String out) {
    var start = out.indexOf("###RESULT_START###");
    var end = out.indexOf("###RESULT_END###");
    if (start == -1 || end == -1) throw new IllegalArgumentException("Balises JSON introuvables");
    return out.substring(start + 18, end).trim();
  }

  private SubmissionResultDTO mapResults(List<RawResult> rawResults, List<TestCase> tests) {
    var map = tests.stream()
            .collect(Collectors.toMap(
                    t -> extractTestMethodName(t.getJunitCode()),
                    t -> t,
                    (e, _) -> e
            ));

    var dtos = rawResults.stream().map(r -> {
      var tc = map.get(r.name());
      var code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      var id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    var success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Echec.", dtos);
  }

  private String extractTestMethodName(String jsCode) {
    if (jsCode == null) return "unknown";
    var m = FUNC_NAME_PATTERN.matcher(jsCode);
    return m.find() ? m.group(1) : "unknown";
  }

  private String cleanJsError(String output, int offset, long maxLines) {
    var sb = new StringBuilder();
    output.lines().forEach(line -> {
      if (isNoise(line)) return;
      var m = JS_ERROR_PATTERN.matcher(line);
      if (m.find()) {
        try {
          var lineNum = Integer.parseInt(m.group(1)) - offset;
          if (lineNum > maxLines) {
            sb.append("⚠️ Il manque probablement une accolade '}' à la fin de votre code.\n");
          } else if (lineNum > 0) {
            line = line.replaceFirst(".*solution\\.js:\\d+", "Ligne " + lineNum);
          } else {
            line = line.replaceFirst(".*solution\\.js:\\d+", "Préambule");
          }
        } catch (NumberFormatException ignored) {
        }
      }
      sb.append(line).append("\n");
    });
    return sb.toString().trim();
  }

  private boolean isNoise(String line) {
    return line.contains("at ") || line.contains("Module.") || line.contains("node:") || line.contains("Node.js v");
  }

  private void deleteDirectory(Path path) {
    if (path == null) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(f -> {
        if (!f.delete()) logger.debug("Non supprimé : {}", f);
      });
    } catch (IOException ignored) {
    }
  }

  private record RawResult(String name, boolean passed, String msg) {
  }

  private record GeneratedScript(String content, int lineOffset) {
  }
}