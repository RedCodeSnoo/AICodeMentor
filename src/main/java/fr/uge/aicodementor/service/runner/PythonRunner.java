package fr.uge.aicodementor.service.runner;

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
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("PYTHON")
@SuppressWarnings("unused") // Justification: Classe injectée via CDI.
public class PythonRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(PythonRunner.class);
  private static final int TIMEOUT_SEC = 5;
  private static final String PYTHON_CMD = System.getProperty("os.name").toLowerCase().contains("win") ? "python" : "python3";

  private static final Pattern ERROR_LINE_PATTERN = Pattern.compile("File \".*?solution\\.py\", line (\\d+)");
  private static final Pattern ERROR_LINE_PATTERN_2 = Pattern.compile("on line (\\d+)");
  private static final Pattern TEST_METHOD_PATTERN = Pattern.compile("def\\s+(test_[a-zA-Z0-9_]+)\\s*\\(");
  private static final String PYTHON_HEADER = """
          import unittest
          import json
          import sys
          import inspect
          
          _t = unittest.TestCase()
          _t.maxDiff = None
          def assert_eq(actual, expected):
              _t.assertEqual(actual, expected)
          """;
  private static final String PYTHON_RUNNER_CODE = """
          # --- RUNNER ---
          if __name__ == '__main__':
              try:
                  class DynamicTestCase(unittest.TestCase): pass
                  import __main__
                  funcs = [obj for name, obj in inspect.getmembers(__main__)
                           if inspect.isfunction(obj) and name.startswith('test_')]
                  for func in funcs:
                      setattr(DynamicTestCase, func.__name__, lambda self, f=func: f())
          
                  class JSONResult(unittest.TestResult):
                      def __init__(self):
                          super().__init__()
                          self.data = []
                      def addSuccess(self, test):
                          self.data.append({"name": test._testMethodName, "passed": True, "msg": "OK"})
                      def addFailure(self, test, err):
                          self.data.append({"name": test._testMethodName, "passed": False, "msg": str(err[1])})
                      def addError(self, test, err):
                          self.data.append({"name": test._testMethodName, "passed": False, "msg": str(err[1])})
          
                  jres = JSONResult()
                  loader = unittest.TestLoader()
                  loader.loadTestsFromTestCase(DynamicTestCase).run(jres)
                  print("###RES###")
                  print(json.dumps(jres.data))
                  print("###END###")
              except Exception as e:
                  print(e)
          """;
  private final ObjectMapper mapper = new ObjectMapper();

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);
    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test.", List.of());
    }

    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_exec_py_");
      return processExecution(tempDir, studentCode, tests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SubmissionResultDTO(false, "INTERRUPTED", "Exécution interrompue.", List.of());
    } catch (IOException e) {
      logger.error("Erreur I/O Python", e);
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = generatePythonScript(code, tests);
    Files.writeString(dir.resolve("solution.py"), generated.content(), StandardCharsets.UTF_8);
    return runPythonProcess(dir, generated.lineOffset(), tests);
  }

  private SubmissionResultDTO runPythonProcess(Path dir, int offset, List<TestCase> tests) throws IOException, InterruptedException {
    var log = dir.resolve("run.log").toFile();
    var pb = new ProcessBuilder(PYTHON_CMD, "solution.py");
    pb.directory(dir.toFile());
    pb.redirectErrorStream(true);
    pb.redirectOutput(log);

    var process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "Temps écoulé.", List.of());
    }

    var output = Files.readString(log.toPath(), StandardCharsets.UTF_8);
    if (!output.contains("###RES###")) {
      return new SubmissionResultDTO(false, "RUNTIME_ERROR", cleanPythonError(output, offset), List.of());
    }
    return parseOutput(output, tests);
  }

  private GeneratedScript generatePythonScript(String studentCode, List<TestCase> tests) {
    var sb = new StringBuilder();
    sb.append(PYTHON_HEADER);
    sb.append("\n# --- CODE ETUDIANT ---\n");
    var offset = (int) sb.toString().lines().count();

    sb.append(studentCode).append("\n\n");
    sb.append("# --- TESTS ---\n");
    for (var test : tests) sb.append(test.getJunitCode()).append("\n\n");
    sb.append(PYTHON_RUNNER_CODE);

    return new GeneratedScript(sb.toString(), offset);
  }

  private String cleanPythonError(String raw, int offset) {
    if (raw == null) return "";
    var pass1 = replaceLineNumbers(raw, offset, ERROR_LINE_PATTERN, "Ligne ");
    var pass2 = replaceLineNumbers(pass1, offset, ERROR_LINE_PATTERN_2, "à la ligne ");
    return pass2.replaceAll("Traceback \\(most recent call last\\):", "Erreur d'exécution :").trim();
  }

  private String replaceLineNumbers(String text, int offset, Pattern pattern, String prefix) {
    var matcher = pattern.matcher(text);
    var sb = new StringBuilder();
    while (matcher.find()) {
      try {
        var line = Integer.parseInt(matcher.group(1)) - offset;
        matcher.appendReplacement(sb, line > 0 ? prefix + line : "Ligne système");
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
      List<RawResult> raws = mapper.readValue(json, type);
      return mapResults(raws, tests);
    } catch (IOException e) {
      return new SubmissionResultDTO(false, "ERROR", "Erreur lecture résultats: " + e.getMessage(), List.of());
    }
  }

  private String extractJson(String out) throws IOException {
    var start = out.indexOf("###RES###");
    var end = out.indexOf("###END###");
    if (start == -1 || end == -1) throw new IOException("Sortie invalide");
    return out.substring(start + 9, end).trim();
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
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo" : "Echec", dtos);
  }

  private Map<String, TestCase> createTestMap(List<TestCase> tests) {
    return tests.stream()
            .filter(t -> extractTestMethodName(t.getJunitCode()) != null)
            .collect(Collectors.toMap(t -> extractTestMethodName(t.getJunitCode()), t -> t, (e, _) -> e));
  }

  private String extractTestMethodName(String code) {
    if (code == null) return null;
    var m = TEST_METHOD_PATTERN.matcher(code);
    return m.find() ? m.group(1) : null;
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

  private record GeneratedScript(String content, int lineOffset) {
  }

  private record RawResult(String name, boolean passed, String msg) {
  }
}