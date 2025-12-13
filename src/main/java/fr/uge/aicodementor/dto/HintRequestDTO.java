package fr.uge.aicodementor.dto;

public record HintRequestDTO(
  Long userId,
  Long testCaseId,
  String studentCode,
  String failingTestCode, // Le code du test qui a échoué (ex: assert(f(5) == 10))
  String errorMessage     // Le message d'erreur (ex: expected: <10> but was: <8>)
) {}