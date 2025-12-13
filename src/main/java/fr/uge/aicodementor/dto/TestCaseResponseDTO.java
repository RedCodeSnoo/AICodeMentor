package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.TestCase;

public record TestCaseResponseDTO(
  Long id,
  String junitCode,
  int orderIndex,
  boolean visible,
  Long exerciseId
) {

  public static TestCaseResponseDTO fromEntity(TestCase tc) {
    return new TestCaseResponseDTO(
      tc.getId(),
      tc.getJunitCode(),
      tc.getOrderIndex(),
      tc.isVisible(),
      tc.getExercise().getId()
    );
  }
}