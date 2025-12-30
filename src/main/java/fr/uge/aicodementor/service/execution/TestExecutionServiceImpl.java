package fr.uge.aicodementor.service.execution;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.service.runner.LanguageRunner;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.UnsatisfiedResolutionException;
import jakarta.enterprise.inject.literal.NamedLiteral;
import jakarta.inject.Inject;

import java.util.List;
import java.util.Objects;

@ApplicationScoped
@SuppressWarnings("unused") // Justification: Bean injecté par CDI
public class TestExecutionServiceImpl implements TestExecutionService {

  @Inject
  @Any
  private Instance<LanguageRunner> runners;

  @Override
  public SubmissionResultDTO executeCode(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);

    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "No tests provided.", List.of());
    }

    var language = resolveLanguage(tests);
    return executeWithRunner(language, studentCode, tests);
  }

  private Language resolveLanguage(List<TestCase> tests) {
    var firstTest = tests.getFirst();
    var exercise = firstTest.getExercise();
    return exercise != null ? exercise.getLanguage() : Language.JAVA;
  }

  private SubmissionResultDTO executeWithRunner(Language language, String code, List<TestCase> tests) {
    try {
      var runner = runners.select(NamedLiteral.of(language.name())).get();
      return runner.execute(code, tests);
    } catch (UnsatisfiedResolutionException e) {
      return new SubmissionResultDTO(false, "UNSUPPORTED_LANGUAGE",
              "No runner found for language: " + language, List.of());
    }
  }
}