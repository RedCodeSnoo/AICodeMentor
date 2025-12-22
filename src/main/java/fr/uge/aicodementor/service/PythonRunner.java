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
import java.nio.charset.Charset;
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
public class PythonRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(PythonRunner.class);
  private static final long TIMEOUT_SEC = 5;
  private final ObjectMapper mapper = new ObjectMapper();

  private static final String PYTHON_CMD = System.getProperty("os.name").toLowerCase().contains("win") ? "python" : "python3";
  private static final int SCRIPT_OFFSET = 7;

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);

    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test à exécuter.", List.of());
    }

    logger.info("🐍 Exécution Python : {} tests reçus", tests.size());
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_exec_py_");
      return processExecution(tempDir, studentCode, tests);
    } catch (Exception e) {
      logger.error("💥 Erreur système Python : {}", e.getMessage());
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur technique (" + e.getMessage() + ")", List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String studentCode, List<TestCase> tests) throws IOException, InterruptedException {
    String fullScript = generatePythonScript(studentCode, tests);
    Path scriptPath = dir.resolve("solution.py");
    Files.writeString(scriptPath, fullScript, StandardCharsets.UTF_8);
    return runPythonProcess(dir, scriptPath, tests);
  }

  private SubmissionResultDTO runPythonProcess(Path dir, Path scriptPath, List<TestCase> tests) throws IOException, InterruptedException {
    File logFile = dir.resolve("run.log").toFile();

    ProcessBuilder pb = new ProcessBuilder(PYTHON_CMD, scriptPath.getFileName().toString());
    pb.directory(dir.toFile());

    pb.environment().put("PYTHONIOENCODING", "utf-8");

    pb.redirectErrorStream(true);
    pb.redirectOutput(logFile);

    logger.debug("Lancement process: {} {}", PYTHON_CMD, scriptPath);
    Process process = pb.start();

    boolean finished = process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS);
    if (!finished) {
      process.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie probable).", List.of());
    }

    String output;
    try {
      output = new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8);
    } catch (Exception e) {
      try {
        output = new String(Files.readAllBytes(logFile.toPath()), Charset.defaultCharset());
      } catch (Exception ex) {
        output = "Impossible de lire la sortie du programme.";
      }
    }

    if (process.exitValue() != 0 && !output.contains("###RESULT_START###")) {
      return new SubmissionResultDTO(false, "RUNTIME_ERROR", "Erreur d'exécution Python :\n" + cleanPythonError(output), List.of());
    }

    return parseOutput(output, tests);
  }

  private String generatePythonScript(String studentCode, List<TestCase> tests) {
    StringBuilder sb = new StringBuilder();

    sb.append("import unittest\n");
    sb.append("import json\n");
    sb.append("import sys\n");
    sb.append("import inspect\n");
    sb.append("import builtins\n\n");

    sb.append("# --- STUDENT CODE ---\n");
    sb.append(studentCode).append("\n\n");

    sb.append("# --- TEST CASES ---\n");
    for (TestCase test : tests) {
      sb.append(test.getJunitCode()).append("\n\n");
    }

    sb.append("# --- CUSTOM RUNNER ---\n");
    sb.append("""
      if __name__ == '__main__':
          try:
              class DynamicTestCase(unittest.TestCase):
                  pass
      
              import __main__
              functions_to_add = []
              for name, obj in inspect.getmembers(__main__):
                  if inspect.isfunction(obj) and name.startswith('test_'):
                      functions_to_add.append((name, obj))
      
              for name, func in functions_to_add:
                  setattr(DynamicTestCase, name, func)
      
              loader = unittest.TestLoader()
              suite = loader.loadTestsFromTestCase(DynamicTestCase)
      
              class JsonTestResult(unittest.TestResult):
                  def __init__(self):
                      super().__init__()
                      self.results_list = []
      
                  def addSuccess(self, test):
                      self.results_list.append({"name": test._testMethodName, "passed": True, "msg": "OK"})
      
                  def addFailure(self, test, err):
                      self.results_list.append({"name": test._testMethodName, "passed": False, "msg": str(err[1])})
      
                  def addError(self, test, err):
                      self.results_list.append({"name": test._testMethodName, "passed": False, "msg": str(err[1])})
      
              json_result = JsonTestResult()
              suite.run(json_result)
      
              print("###RESULT_START###")
              print(json.dumps(json_result.results_list))
              print("###RESULT_END###")
          except Exception as e:
              print(f"FATAL ERROR IN RUNNER: {e}")
      """);

    return sb.toString();
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    try {
      int start = out.indexOf("###RESULT_START###");
      int end = out.indexOf("###RESULT_END###");

      if (start == -1 || end == -1) {
        return new SubmissionResultDTO(false, "ERROR", "Erreur d'exécution :\n" + cleanPythonError(out), List.of());
      }

      String json = out.substring(start + 18, end).trim();
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(json, type);

      return mapResults(results, tests);

    } catch (Exception e) {
      return new SubmissionResultDTO(false, "PARSE_ERROR", "Erreur lecture résultats : " + e.getMessage(), List.of());
    }
  }

  private SubmissionResultDTO mapResults(List<RawResult> rawResults, List<TestCase> tests) {
    Map<String, TestCase> testMap = tests.stream()
      .collect(Collectors.toMap(
        t -> extractTestMethodName(t.getJunitCode()),
        t -> t,
        (a, b) -> a
      ));

    List<TestResultDTO> dtos = rawResults.stream().map(r -> {
      TestCase tc = testMap.get(r.name());
      String code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      Long id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    boolean success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Echec.", dtos);
  }

  private String extractTestMethodName(String pythonCode) {
    if (pythonCode == null) return "unknown";
    var matcher = Pattern.compile("def\\s+(test_\\w+)").matcher(pythonCode);
    return matcher.find() ? matcher.group(1) : "unknown";
  }

  private String cleanPythonError(String output) {
    var matcher = Pattern.compile("File \".*solution\\.py\", line (\\d+)").matcher(output);
    var sb = new StringBuilder();
    while (matcher.find()) {
      try {
        int line = Integer.parseInt(matcher.group(1));
        int realLine = Math.max(1, line - SCRIPT_OFFSET);
        matcher.appendReplacement(sb, "Ligne " + realLine);
      } catch (Exception e) {
        matcher.appendReplacement(sb, matcher.group(0));
      }
    }
    matcher.appendTail(sb);
    output = sb.toString();

    matcher = Pattern.compile("line (\\d+)").matcher(output);
    sb = new StringBuilder();
    while (matcher.find()) {
      try {
        int line = Integer.parseInt(matcher.group(1));
        if (line > SCRIPT_OFFSET) {
          int realLine = line - SCRIPT_OFFSET;
          matcher.appendReplacement(sb, "ligne " + realLine);
        } else {
          matcher.appendReplacement(sb, matcher.group(0));
        }
      } catch (Exception e) {
        matcher.appendReplacement(sb, matcher.group(0));
      }
    }
    matcher.appendTail(sb);
    return sb.toString();
  }

  private void deleteDirectory(Path path) {
    if (path == null || !Files.exists(path)) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
    } catch (IOException e) {
      logger.warn("Erreur suppression dossier temp: {}", e.getMessage());
    }
  }

  private record RawResult(String name, boolean passed, String msg) {
  }
}