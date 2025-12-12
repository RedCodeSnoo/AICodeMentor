package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

public interface LLMService {
  LLMGenerationResultDTO generateExercise(String prompt);

  String generateHint(String description, String solutionCode, String studentCode, String failingTest, String error);

  String refineTitle(String current, String instruction);
  String refineDescription(String current, String instruction);
  String refineSignature(String current, String instruction);
  String refineSolution(String currentCode, String signature, String instruction);
  String refineTest(String currentTest, String context, String signature, String description, String instruction);
}