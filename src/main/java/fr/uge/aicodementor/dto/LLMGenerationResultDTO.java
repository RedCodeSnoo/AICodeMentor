package fr.uge.aicodementor.dto;

import java.util.List;

public record LLMGenerationResultDTO(
  String title,
  String description,
  String difficulty,
  String language,
  String functionSignature,
  String solutionCode,
  List<TestCaseDTO> testCases
) {
  public LLMGenerationResultDTO {
    testCases = testCases == null ? List.of() : List.copyOf(testCases);
  }

  public record TestCaseDTO(
    String junitCode,
    boolean visible
  ) {}
}