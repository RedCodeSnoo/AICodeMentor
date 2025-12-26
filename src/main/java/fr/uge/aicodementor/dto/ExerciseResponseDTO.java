package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.Language;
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

  public record UserSummaryDTO(Long id, String email, String firstName, String lastName) {}
  public record ConceptDTO(Long id, String name) {}

  public static ExerciseResponseDTO fromEntity(Exercise ex) {
    var creator = ex.getCreatedBy();
    var userDto = new UserSummaryDTO(
      creator.getId(),
      creator.getEmail(),
      creator.getFirstName(),
      creator.getLastName()
    );

    var conceptsDto = ex.getConcepts().stream()
      .map(c -> new ConceptDTO(c.getId(), c.getName()))
      .toList();

    return new ExerciseResponseDTO(
      ex.getId(),
      ex.getTitle(),
      ex.getDescription(),
      ex.getDifficulty(),
      ex.getLanguage(),
      ex.getFunctionSignature(),
      ex.getSolutionCode(),
      ex.isPublished(),
      ex.getCreatedAt(),
      ex.getUpdatedAt(),
      userDto,
      conceptsDto
    );
  }
}