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
  public record TestCaseDTO(
    String input,
    String expectedOutput,
    boolean visible
  ) {}
}