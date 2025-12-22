package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Language;

public record CreateExercisePromptDTO(
  String prompt,
  String difficulty,
  Long teacherId,
  Language language
) {}