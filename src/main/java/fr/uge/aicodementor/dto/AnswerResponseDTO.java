package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Answer;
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

  public record UserSummaryDTO(Long id, String email, String fullName) {}

  public record ResultDTO(boolean passed, String message, String hint, int executionTimeMs) {}

  public static AnswerResponseDTO fromEntity(Answer answer) {
    return new AnswerResponseDTO(
      answer.getId(),
      answer.getCode(),
      answer.getStatus(),
      answer.getFeedback(),
      answer.getAnsweredAt(),
      answer.getExercise().getId(),
      new UserSummaryDTO(
        answer.getAnsweredBy().getId(),
        answer.getAnsweredBy().getEmail(),
        answer.getAnsweredBy().getFirstName() + " " + answer.getAnsweredBy().getLastName()
      ),
      answer.getResults().stream().map(r -> new ResultDTO(
        r.isPassed(), r.getMessage(), r.getHint(), r.getExecutionTimeMs()
      )).toList()
    );
  }
}