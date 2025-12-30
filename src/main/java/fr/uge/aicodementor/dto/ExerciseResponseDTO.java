package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;

import java.time.LocalDateTime;
import java.util.List;

public record ExerciseResponseDTO(
        Long id,
        String title,
        String description,
        Difficulty difficulty,
        Language language,
        String functionSignature,
        String solutionCode,
        boolean published,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        UserSummaryDTO createdBy,
        List<ConceptDTO> concepts
) {

  public ExerciseResponseDTO {
    concepts = concepts != null ? List.copyOf(concepts) : List.of();
  }

  public record UserSummaryDTO(Long id, String email, String firstName, String lastName) {
  }

  public record ConceptDTO(Long id, String name) {
  }

}