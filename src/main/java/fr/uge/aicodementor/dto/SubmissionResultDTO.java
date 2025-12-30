package fr.uge.aicodementor.dto;

import java.util.List;

public record SubmissionResultDTO(
        boolean success,
        String globalStatus,
        String feedback,
        List<TestResultDTO> results
) {
  public SubmissionResultDTO {
    results = results == null ? List.of() : List.copyOf(results);
  }

  public record TestResultDTO(
          Long testCaseId,
          String testName,
          boolean passed,
          String message,
          String hint,
          String testCode
  ) {
  }
}