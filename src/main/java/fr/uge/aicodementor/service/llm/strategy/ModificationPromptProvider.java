package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.service.generation.ExerciseContext;

@FunctionalInterface
public interface ModificationPromptProvider {

  ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String instruction);

  record ModificationPrompt(String system, String user) {
  }
}