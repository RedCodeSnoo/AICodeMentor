package fr.uge.aicodementor.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UpdateExerciseDTO(
        String title,
        String description,
        Difficulty difficulty,
        Language language,
        String functionSignature,
        String solutionCode,
        boolean published,
        List<String> concepts,
        List<TestCaseDTO> testCases
) {
  public UpdateExerciseDTO {
    testCases = testCases == null ? List.of() : List.copyOf(testCases);
    concepts = concepts == null ? List.of() : List.copyOf(concepts);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record TestCaseDTO(
          Long id,
          String junitCode,
          boolean visible,
          Integer orderIndex
  ) {
  }
}