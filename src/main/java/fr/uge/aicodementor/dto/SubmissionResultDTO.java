package fr.uge.aicodementor.dto;

import java.util.List;

public record SubmissionResultDTO(
  String globalStatus,
  String feedback,
  List<TestResultDTO> results
) {
  public SubmissionResultDTO {
    results = results == null ? List.of() : List.copyOf(results);
  }

  public record TestResultDTO(
    Long testCaseId,
    boolean passed,
    String message,
    String hint
  ) {}
}