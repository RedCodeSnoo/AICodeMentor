package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Exercise;

public record CreateTestCaseDTO(
  String input,
  String expectedOutput,
  int orderIndex,
  boolean visible,
  Long exerciseId // pas l'objet exercice mais son id
) {
}
