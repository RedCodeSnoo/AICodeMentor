package fr.uge.aicodementor.dto;

public record CreateExercisePromptDTO(
  String prompt,
  Long teacherId
) {}