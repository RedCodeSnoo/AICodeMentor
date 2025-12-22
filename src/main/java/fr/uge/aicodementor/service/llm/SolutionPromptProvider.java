package fr.uge.aicodementor.service.llm;

@FunctionalInterface
public interface SolutionPromptProvider {
  String getSolutionPrompt();
}