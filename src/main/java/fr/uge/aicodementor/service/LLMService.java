package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import java.util.List;

public interface LLMService {

  LLMGenerationResultDTO generateExercise(String prompt);

  String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context);

  String generateHint(String description, String solutionCode, String studentCode, String failingTest, String error);

  record ExerciseContext(
    String description,
    String signature,
    String solutionCode,
    List<String> existingTests
  ) {}
}