package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

import java.util.List;
import java.util.function.Consumer;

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

  void streamSkeleton(String userPrompt, Consumer<String> onToken);
  void streamSolution(String jsonSkeleton, Consumer<String> onToken);
  void streamTests(String jsonSkeleton, Consumer<String> onToken);
  LLMGenerationResultDTO assembleResult(String jsonSkeleton, String solutionCode, String testsCode);
}