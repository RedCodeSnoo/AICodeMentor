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

import java.util.*;
import java.util.stream.Collectors;

@ApplicationScoped
public class TestExecutionServiceImpl implements TestExecutionService {

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    return executeCode(studentCode, exercise.getTestCases());
  }

  @Override
  public SubmissionResultDTO executeCode(String codeToRun, List<TestCase> tests) {
    String className = "Exercise_" + System.nanoTime();

    try {
      if (tests == null || tests.isEmpty()) {
        return new SubmissionResultDTO(false, "ERROR", "Aucun test configuré.", List.of());
      }

      // 1. Assemblage
      StringBuilder sb = new StringBuilder();
      List<String> imports = new ArrayList<>();
      StringBuilder studentBody = new StringBuilder();

      extractImports(codeToRun, imports, studentBody);

      sb.append("package fr.uge.aicodementor.dynamic;\n\n");
      sb.append("import java.util.*;\n");
      sb.append("import java.util.stream.*;\n");
      sb.append("import java.util.function.*;\n");
      sb.append("import org.junit.jupiter.api.*;\n");
      sb.append("import static org.junit.jupiter.api.Assertions.*;\n");

      imports.stream().distinct().forEach(i -> sb.append(i).append("\n"));

      sb.append("\npublic class ").append(className).append(" {\n\n");
      sb.append("// --- STUDENT CODE ---\n");

      long lineOffset = sb.toString().lines().count();

      sb.append(studentBody).append("\n\n");
      sb.append("// --- TESTS ---\n");
      for (TestCase tc : tests) {
        sb.append(tc.getJunitCode()).append("\n\n");
      }
      sb.append("}\n");

      String fullSource = sb.toString();

      // 2. Compilation
      Class<?> compiledClass = JavaDynamicCompiler.compile(className, fullSource, lineOffset);

      // 3. Exécution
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
      String trimmed = line.trim();
      if (trimmed.startsWith("import ") && trimmed.endsWith(";")) {
        imports.add(line);
      } else if (!trimmed.startsWith("package ")) {
        body.append(line).append("\n");
      }
    });
  }

  private SubmissionResultDTO runJUnitTests(Class<?> testClass, List<TestCase> dbTestCases) {
    var launcher = LauncherFactory.create();
    List<SubmissionResultDTO.TestResultDTO> detailedResults = new ArrayList<>();

    TestExecutionListener listener = new TestExecutionListener() {
      @Override
      public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult testExecutionResult) {
        if (testIdentifier.isTest()) {
          String methodName = testIdentifier.getDisplayName().replace("()", "");

          TestCase matchedTestCase = dbTestCases.stream()
            .filter(tc -> tc.getJunitCode().contains(methodName))
            .findFirst()
            .orElse(null);

          Long testId = matchedTestCase != null ? matchedTestCase.getId() : null;

          // --- MODIFICATION ICI : Pas d'indice statique ---
          String hint = null;
          // On n'appelle plus getHint() puisqu'il n'existe pas dans ton entité.
          // ------------------------------------------------

          String codeToSend = null;
          if (matchedTestCase != null && matchedTestCase.isVisible()) {
            codeToSend = matchedTestCase.getJunitCode();
          }

          boolean passed = testExecutionResult.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
          String message = null;

          if (!passed) {
            Throwable error = testExecutionResult.getThrowable().orElse(null);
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
            hint, // Sera null
            codeToSend
          ));
        }
      }
    };

    launcher.registerTestExecutionListeners(listener);
    launcher.execute(LauncherDiscoveryRequestBuilder.request()
      .selectors(DiscoverySelectors.selectClass(testClass))
      .build());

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
}