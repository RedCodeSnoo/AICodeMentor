package fr.uge.aicodementor.dto;

public record CreateExerciseDTO(
  String title,
  String description,
  String difficulty,
  String language,
  String functionSignature,
  String solutionCode,
  Long createdById // on ne passe pas directement l’objet User, juste son ID
) {}
