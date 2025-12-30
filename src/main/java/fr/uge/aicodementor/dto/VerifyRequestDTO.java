package fr.uge.aicodementor.dto;

import java.util.List;

public record VerifyRequestDTO(
        String solutionCode,
        List<String> testCodes
) {

  public VerifyRequestDTO {
    testCodes = testCodes != null ? List.copyOf(testCodes) : List.of();
  }
}