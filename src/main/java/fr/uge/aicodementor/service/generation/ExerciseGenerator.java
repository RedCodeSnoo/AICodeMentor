package fr.uge.aicodementor.service.generation;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.entity.Language;

@FunctionalInterface
public interface ExerciseGenerator {
  LLMGenerationResultDTO generateExercise(String prompt, Language language);
}