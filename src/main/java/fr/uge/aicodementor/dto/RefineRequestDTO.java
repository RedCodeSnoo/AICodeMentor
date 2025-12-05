package fr.uge.aicodementor.dto;

public record RefineRequestDTO(
  String targetType,
  Long targetId,
  String instruction,
  String currentContent
) {}