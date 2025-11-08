package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Language;

public record CreateExerciseDTO(
  String title,
  String description,
  Difficulty difficulty,
  Language language,
  String functionSignature,
  String solutionCode,
  Long createdById // on ne passe pas directement l’objet User, juste son ID
) {}
