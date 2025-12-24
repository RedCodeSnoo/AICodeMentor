package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.service.ExerciseContext;

@FunctionalInterface
public interface ModificationPromptProvider {

  ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String instruction);

  record ModificationPrompt(String system, String user) {}
}