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
import java.util.List;
import java.util.Objects;


@ApplicationScoped
public class TestExecutionServiceImpl implements TestExecutionService {

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(exercise);
    return executeCode(studentCode, exercise.getTestCases());
  }

  @Override
  public SubmissionResultDTO executeCode(String codeToRun, List<TestCase> tests) {
    Objects.requireNonNull(codeToRun);
    Objects.requireNonNull(tests);
    var className = "Exercise_" + System.nanoTime();

    try {
      if (tests == null || tests.isEmpty()) {
        return new SubmissionResultDTO(false, "ERROR", "Aucun test configuré.", List.of());
      }

      // 1. Assemblage
      var sb = new StringBuilder();
      var imports = new ArrayList<String>();
      var studentBody = new StringBuilder();

      extractImports(codeToRun, imports, studentBody);

      sb.append("package fr.uge.aicodementor.dynamic;\n\n");

      // --- Packages Utilitaires Standards ---
      sb.append("import java.util.*;\n");              // List, Map, Set, Arrays, Optional...
      sb.append("import java.util.stream.*;\n");       // Stream, Collectors, IntStream...
      sb.append("import java.util.function.*;\n");     // Function, Predicate, Supplier...
      sb.append("import java.util.regex.*;\n");        // Pattern, Matcher (utile pour les exos String)
      sb.append("import java.math.*;\n");              // BigInteger, BigDecimal (utile pour les exos Maths)
      sb.append("import java.lang.reflect.*;\n");      // Array (utile pour les Tableaux génériques)

      // --- Imports Statiques "Confort" (Plus besoin de préfixer) ---
      sb.append("import static java.lang.Math.*;\n");          // abs, min, max, pow, sqrt...
      sb.append("import static java.util.Objects.*;\n");       // requireNonNull, checkIndex, isNull...
      sb.append("import static java.util.Arrays.*;\n");        // asList, sort...
      sb.append("import static java.util.Collections.*;\n");   // emptyList, reverse, shuffle...

      // --- JUnit (Tests) ---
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

      // 2. Compilation
      var compiledClass = JavaDynamicCompiler.compile(className, fullSource, lineOffset);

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
        Objects.requireNonNull(testIdentifier);
        Objects.requireNonNull(testExecutionResult);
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