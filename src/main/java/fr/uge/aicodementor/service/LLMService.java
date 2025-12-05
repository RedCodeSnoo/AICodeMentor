package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

public interface LLMService {
  LLMGenerationResultDTO generateExercise(String prompt);
  String generateHint(String description, String studentCode, String failingTest, String error);
}