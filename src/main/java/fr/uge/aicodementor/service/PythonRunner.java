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

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    if (tests.isEmpty()) return new SubmissionResultDTO(false, "ERROR", "Aucun test.", List.of());
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_exec_py_");
      String fullScript = generatePythonScript(studentCode, tests);
      Files.writeString(tempDir.resolve("solution.py"), fullScript, StandardCharsets.UTF_8);
      return runPythonProcess(tempDir);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "ERROR", e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO runPythonProcess(Path dir) throws IOException, InterruptedException {
    ProcessBuilder pb = new ProcessBuilder(PYTHON_CMD, "solution.py");
    pb.directory(dir.toFile());
    pb.redirectErrorStream(true);
    File log = dir.resolve("run.log").toFile();
    pb.redirectOutput(log);

    if (!pb.start().waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      return new SubmissionResultDTO(false, "TIMEOUT", "Temps écoulé.", List.of());
    }

    String output = Files.readString(log.toPath(), StandardCharsets.UTF_8);
    return parseOutput(output);
  }

  private String generatePythonScript(String studentCode, List<TestCase> tests) {
    StringBuilder sb = new StringBuilder();
    sb.append("""
      import unittest
      import json
      import sys
      import inspect
      
      # Helper pour avoir des beaux messages d'erreur comme en Java
      _t = unittest.TestCase()
      _t.maxDiff = None
      def assert_eq(actual, expected):
          _t.assertEqual(actual, expected)
      
      """);

    sb.append("# --- CODE ETUDIANT ---\n").append(studentCode).append("\n\n");
    sb.append("# --- TESTS ---\n");
    for (TestCase test : tests) sb.append(test.getJunitCode()).append("\n\n");

    sb.append("""
      # --- RUNNER ---
      if __name__ == '__main__':
          try:
              class DynamicTestCase(unittest.TestCase): pass
              import __main__
              
              # On récupère toutes les fonctions test_
              funcs = [obj for name, obj in inspect.getmembers(__main__) 
                       if inspect.isfunction(obj) and name.startswith('test_')]
              
              for func in funcs:
                  # Wrapper pour virer le 'self'
                  def mk_wrap(f):
                      return lambda self: f()
                  setattr(DynamicTestCase, func.__name__, mk_wrap(func))
                  
              runner = unittest.TextTestRunner(stream=sys.stdout, verbosity=0)
              result = runner.run(unittest.TestLoader().loadTestsFromTestCase(DynamicTestCase))
              
              res_list = []
              # Succès
              for t in [x for x in dir(DynamicTestCase) if x.startswith('test_')]:
                   # Astuce: on reconstruit la liste car result ne stocke que les échecs
                   pass 
              
              # On doit mapper manuellement car unittest est chiant avec les noms dynamiques
              # Approche simplifiée : on utilise une classe Result custom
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
              unittest.TestLoader().loadTestsFromTestCase(DynamicTestCase).run(jres)
              
              print("###RES###")
              print(json.dumps(jres.data))
              print("###END###")
          except Exception as e:
              print(e)
      """);
    return sb.toString();
  }

  private SubmissionResultDTO parseOutput(String out) {
    try {
      if (!out.contains("###RES###")) return new SubmissionResultDTO(false, "ERROR", "Erreur script:\n" + out, List.of());
      String json = out.substring(out.indexOf("###RES###") + 9, out.indexOf("###END###")).trim();
      List<RawResult> raws = mapper.readValue(json, mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class));

      List<TestResultDTO> dtos = raws.stream().map(r ->
        new TestResultDTO(null, r.name(), r.passed(), r.msg(), null, null)
      ).toList();

      boolean success = dtos.stream().allMatch(TestResultDTO::passed);
      return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo" : "Echec", dtos);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "ERROR", e.getMessage(), List.of());
    }
  }

  private void deleteDirectory(Path path) { /* comme avant */ }
  private record RawResult(String name, boolean passed, String msg) {}
}