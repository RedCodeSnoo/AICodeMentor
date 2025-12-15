package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO.TestResultDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.service.JavaDynamicCompiler.CompilationException;
import jakarta.enterprise.context.ApplicationScoped;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.engine.discovery.DiscoverySelectors;

import java.util.*;
import java.util.concurrent.*;

@ApplicationScoped
@SuppressWarnings("unused") // Justification: Injecté via CDI
public class TestExecutionServiceImpl implements TestExecutionService {

  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    Objects.requireNonNull(studentCode);
    return executeCode(studentCode, exercise.getTestCases());
  }

  @Override
  public SubmissionResultDTO executeCode(String code, List<TestCase> tests) {
    var future = executor.submit(() -> executeInternal(code, tests));
    try {
      return future.get(10, TimeUnit.SECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (> 10s).", List.of());
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur : " + e.getMessage(), List.of());
    }
  }

  private SubmissionResultDTO executeInternal(String code, List<TestCase> tests) {
    if (tests.isEmpty()) return new SubmissionResultDTO(false, "ERROR", "Aucun test.", List.of());
    var className = "Exercise_" + System.nanoTime();
    var sourceData = prepareSource(className, code, tests);

    try {
      var clazz = JavaDynamicCompiler.compile(className, sourceData.code(), sourceData.offset());
      return runJUnitTests(clazz, tests);
    } catch (CompilationException e) {
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", e.getMessage(), List.of());
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", e.getMessage(), List.of());
    }
  }

  private SourceData prepareSource(String className, String code, List<TestCase> tests) {
    var sb = new StringBuilder();
    var imports = new ArrayList<String>();
    var body = new StringBuilder();
    extractImports(code, imports, body);

    sb.append("package fr.uge.aicodementor.dynamic;\n\n");
    addDefaultImports(sb);
    imports.stream().distinct().forEach(i -> sb.append(i).append("\n"));

    sb.append("\npublic class ").append(className).append(" {\n\n// --- STUDENT CODE ---\n");
    long offset = sb.toString().lines().count();

    sb.append(body).append("\n\n// --- TESTS ---\n");
    tests.forEach(t -> sb.append(t.getJunitCode()).append("\n\n"));
    sb.append("}\n");
    return new SourceData(sb.toString(), offset);
  }

  private void addDefaultImports(StringBuilder sb) {
    sb.append("import java.util.*;\nimport java.util.stream.*;\nimport java.util.function.*;\n");
    sb.append("import java.util.regex.*;\nimport java.math.*;\nimport java.lang.reflect.*;\n");
    sb.append("import static java.lang.Math.*;\nimport static java.util.Objects.*;\n");
    sb.append("import static java.util.Arrays.*;\nimport static java.util.Collections.*;\n");
    sb.append("import org.junit.jupiter.api.*;\nimport static org.junit.jupiter.api.Assertions.*;\n");
  }

  private void extractImports(String code, List<String> imports, StringBuilder body) {
    if (code == null) return;
    code.lines().forEach(line -> {
      if (line.trim().startsWith("import ") && line.trim().endsWith(";")) imports.add(line);
      else if (!line.trim().startsWith("package ")) body.append(line).append("\n");
    });
  }

  private SubmissionResultDTO runJUnitTests(Class<?> clazz, List<TestCase> tests) {
    var launcher = LauncherFactory.create();
    var results = new ArrayList<TestResultDTO>();
    launcher.registerTestExecutionListeners(createListener(tests, results));
    launcher.execute(LauncherDiscoveryRequestBuilder.request().selectors(DiscoverySelectors.selectClass(clazz)).build());

    results.sort(Comparator.comparingInt(r -> {
      for (int i = 0; i < tests.size(); i++) {
        if (tests.get(i).getJunitCode().contains(r.testName())) return i;
      }
      return Integer.MAX_VALUE;
    }));
    return buildFinalResult(results);
  }

  private TestExecutionListener createListener(List<TestCase> tests, List<TestResultDTO> results) {
    return new TestExecutionListener() {
      @Override
      public void executionFinished(TestIdentifier id, TestExecutionResult res) {
        if (id.isTest()) results.add(createTestResult(id, res, tests));
      }
    };
  }

  private TestResultDTO createTestResult(TestIdentifier id, TestExecutionResult res, List<TestCase> tests) {
    var name = id.getDisplayName().replace("()", "");
    var tc = tests.stream().filter(t -> t.getJunitCode().contains(name)).findFirst().orElse(null);
    var passed = res.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
    String msg;
    if (passed) msg = "Test validé.";
    else {
      var err = res.getThrowable().orElse(null);
      msg = (err != null && err.getMessage() != null) ? err.getMessage() : "Erreur inconnue";
    }
    return new TestResultDTO(tc != null ? tc.getId() : null, name, passed, msg, null, (tc != null && tc.isVisible()) ? tc.getJunitCode() : null);
  }

  private SubmissionResultDTO buildFinalResult(List<TestResultDTO> results) {
    var success = !results.isEmpty() && results.stream().allMatch(TestResultDTO::passed);
    var failCount = results.stream().filter(r -> !r.passed()).count();
    var feedback = success ? "Bravo ! Tout est valide." : "Échecs : " + failCount + "/" + results.size();
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", feedback, results);
  }

  private record SourceData(String code, long offset) {}
}