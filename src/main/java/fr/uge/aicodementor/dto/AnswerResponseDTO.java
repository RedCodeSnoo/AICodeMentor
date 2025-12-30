package fr.uge.aicodementor.dto;

import java.time.LocalDateTime;
import java.util.List;

public record AnswerResponseDTO(
        Long id,
        String code,
        String status,
        String feedback,
        LocalDateTime answeredAt,
        Long exerciseId,
        UserSummaryDTO answeredBy,
        List<ResultDTO> results
) {

  public AnswerResponseDTO {
    results = results != null ? List.copyOf(results) : List.of();
  }

  public record UserSummaryDTO(Long id, String email, String fullName) {
  }

  public record ResultDTO(boolean passed, String message, String hint, int executionTimeMs) {
  }

}