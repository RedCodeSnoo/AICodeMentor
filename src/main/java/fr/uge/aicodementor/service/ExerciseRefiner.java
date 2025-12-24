package fr.uge.aicodementor.service;

@FunctionalInterface
public interface ExerciseRefiner {
  String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context);
}