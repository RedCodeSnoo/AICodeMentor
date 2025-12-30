package fr.uge.aicodementor.service.generation;

import fr.uge.aicodementor.enums.Language;

import java.util.List;

public record ExerciseContext(
        String description,
        String signature,
        String solutionCode,
        List<String> existingTests,
        Language language
) {

  public ExerciseContext {
    existingTests = existingTests != null ? List.copyOf(existingTests) : List.of();
  }
}