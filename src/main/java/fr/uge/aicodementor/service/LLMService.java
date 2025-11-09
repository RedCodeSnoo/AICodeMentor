package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

public interface LLMService {
  LLMGenerationResultDTO generateExercise(String prompt);
}