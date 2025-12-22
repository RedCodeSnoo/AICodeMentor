package fr.uge.aicodementor.service;

import fr.uge.aicodementor.service.LLMService.ExerciseContext;

@FunctionalInterface
public interface ExerciseRefiner {
  String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context);
}