package fr.uge.aicodementor.dto;

public record CreateAnswerDTO(
  String code,
  String status,
  String feedback,
  Long answeredById, // pas l'objet User mais son id
  Long exerciseId // pas l'objet exercice mais son id
) {
  }