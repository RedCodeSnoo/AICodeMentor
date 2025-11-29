package fr.uge.aicodementor.dto;

public record CreateTestCaseDTO(
  String junitCode,
  int orderIndex,
  boolean visible,
  Long exerciseId
) {
}