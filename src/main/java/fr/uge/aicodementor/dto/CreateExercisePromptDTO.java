package fr.uge.aicodementor.dto;

public record CreateExercisePromptDTO(
  String prompt,
  String difficulty,
  Long teacherId
) {}