package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Language;
import java.util.List;

public record UpdateExerciseDTO(
  String title,
  String description,
  Difficulty difficulty,
  Language language,
  String functionSignature,
  String solutionCode,
  boolean published,
  List<TestCaseDTO> testCases
) {
  public record TestCaseDTO(
    Long id,
    String junitCode,
    boolean visible
  ) {}
}