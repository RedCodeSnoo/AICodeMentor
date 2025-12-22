package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import java.util.List;

@ApplicationScoped
public class TestExecutionServiceImpl implements TestExecutionService {

  @Inject
  @Any
  Instance<LanguageRunner> runners;

  @Override
  public SubmissionResultDTO executeCode(String studentCode, List<TestCase> tests) {
    if (tests == null || tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test fourni.", List.of());
    }

    Language language = tests.getFirst().getExercise().getLanguage();
    if (language == null) language = Language.JAVA;

    try {
      var runner = runners.select(new NamedLiteral(language.name())).get();
      return runner.execute(studentCode, tests);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "UNSUPPORTED_LANGUAGE",
        "Aucun exécuteur trouvé pour le langage : " + language, List.of());
    }
  }

  public static class NamedLiteral extends AnnotationLiteral<Named> implements Named {
    private final String value;

    public NamedLiteral(String value) {
      this.value = value;
    }

    @Override
    public String value() {
      return value;
    }
  }
}