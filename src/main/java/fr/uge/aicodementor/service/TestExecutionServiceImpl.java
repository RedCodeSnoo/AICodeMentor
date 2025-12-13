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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;


@ApplicationScoped
public class TestExecutionServiceImpl implements TestExecutionService {

  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(exercise);
    return executeCode(studentCode, exercise.getTestCases());
  }

  @Override
  public SubmissionResultDTO executeCode(String codeToRun, List<TestCase> tests) {

    var future = executor.submit(() -> executeInternal(codeToRun, tests));

    try {
      return future.get(10, TimeUnit.SECONDS);
    } catch (TimeoutException e) {
      future.cancel(true); // On essaie d'interrompre le thread
      return new SubmissionResultDTO(
        false,
        "TIMEOUT",
        "⏱️ Temps écoulé ! Votre code prend trop de temps (> 10s). Vérifiez si vous n'avez pas une boucle infinie (while(true)...).",
        List.of()
      );
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Exécution interrompue.", List.of());
    } catch (ExecutionException e) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur interne : " + e.getCause().getMessage(), List.of());
    }
  }

  private SubmissionResultDTO executeInternal(String codeToRun, List<TestCase> tests) {
    Objects.requireNonNull(codeToRun);
    Objects.requireNonNull(tests);
    var className = "Exercise_" + System.nanoTime();

    try {
      if (tests.isEmpty()) {
        return new SubmissionResultDTO(false, "ERROR", "Aucun test configuré.", List.of());
      }

      var sb = new StringBuilder();
      var imports = new ArrayList<String>();
      var studentBody = new StringBuilder();

      extractImports(codeToRun, imports, studentBody);

      sb.append("package fr.uge.aicodementor.dynamic;\n\n");

      sb.append("import java.util.*;\n");
      sb.append("import java.util.stream.*;\n");
      sb.append("import java.util.function.*;\n");
      sb.append("import java.util.regex.*;\n");
      sb.append("import java.math.*;\n");
      sb.append("import java.lang.reflect.*;\n");

      sb.append("import static java.lang.Math.*;\n");
      sb.append("import static java.util.Objects.*;\n");
      sb.append("import static java.util.Arrays.*;\n");
      sb.append("import static java.util.Collections.*;\n");

      sb.append("import org.junit.jupiter.api.*;\n");
      sb.append("import static org.junit.jupiter.api.Assertions.*;\n");

      imports.stream().distinct().forEach(i -> sb.append(i).append("\n"));

      sb.append("\npublic class ").append(className).append(" {\n\n");
      sb.append("// --- STUDENT CODE ---\n");

      var lineOffset = sb.toString().lines().count();

      sb.append(studentBody).append("\n\n");
      sb.append("// --- TESTS ---\n");
      for (var tc : tests) {
        sb.append(tc.getJunitCode()).append("\n\n");
      }
      sb.append("}\n");

      var fullSource = sb.toString();

      var compiledClass = JavaDynamicCompiler.compile(className, fullSource, lineOffset);

      return runJUnitTests(compiledClass, tests);

    } catch (JavaDynamicCompiler.CompilationException e) {
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", e.getMessage(), List.of());
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur système: " + e.getMessage(), List.of());
    }
  }

  private void extractImports(String code, List<String> imports, StringBuilder body) {
    if (code == null) return;
    code.lines().forEach(line -> {
      var trimmed = line.trim();
      if (trimmed.startsWith("import ") && trimmed.endsWith(";")) {
        imports.add(line);
      } else if (!trimmed.startsWith("package ")) {
        body.append(line).append("\n");
      }
    });
  }

  private SubmissionResultDTO runJUnitTests(Class<?> testClass, List<TestCase> dbTestCases) {
    var launcher = LauncherFactory.create();
    var detailedResults = new ArrayList<SubmissionResultDTO.TestResultDTO>();

    var listener = new TestExecutionListener() {
      @Override
      public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult testExecutionResult) {
        if (testIdentifier.isTest()) {
          var methodName = testIdentifier.getDisplayName().replace("()", "");

          var matchedTestCase = dbTestCases.stream()
            .filter(tc -> tc.getJunitCode().contains(methodName))
            .findFirst()
            .orElse(null);

          var testId = matchedTestCase != null ? matchedTestCase.getId() : null;

          String codeToSend = null;
          if (matchedTestCase != null && matchedTestCase.isVisible()) {
            codeToSend = matchedTestCase.getJunitCode();
          }

          var passed = testExecutionResult.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
          String message = null;

          if (!passed) {
            var error = testExecutionResult.getThrowable().orElse(null);
            message = error != null ? error.getMessage() : "Erreur inconnue";
            if (message == null) message = error.getClass().getSimpleName();
          } else {
            message = "Test validé avec succès.";
          }

          detailedResults.add(new SubmissionResultDTO.TestResultDTO(
            testId,
            methodName,
            passed,
            message,
            null,
            codeToSend
          ));
        }
      }
    };

    launcher.registerTestExecutionListeners(listener);
    launcher.execute(LauncherDiscoveryRequestBuilder.request()
      .selectors(DiscoverySelectors.selectClass(testClass))
      .build());

    detailedResults.sort(Comparator.comparingInt(res -> {
      for (int i = 0; i < dbTestCases.size(); i++) {
        if (dbTestCases.get(i).getJunitCode().contains(res.testName())) {
          return i;
        }
      }
      return Integer.MAX_VALUE;
    }));

    var globalSuccess = !detailedResults.isEmpty() &&
      detailedResults.stream().allMatch(SubmissionResultDTO.TestResultDTO::passed);

    var feedback = globalSuccess
      ? "Tous les tests sont validés. Bravo !"
      : "Certains tests ont échoué (" + detailedResults.stream().filter(r -> !r.passed()).count() + "/" + detailedResults.size() + ")";

    return new SubmissionResultDTO(
      globalSuccess,
      globalSuccess ? "SUCCESS" : "FAILED",
      feedback,
      detailedResults
    );
  }
}