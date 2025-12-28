package fr.uge.aicodementor.service.llm.strategy;

@FunctionalInterface
public interface SolutionPromptProvider {
  String getSolutionPrompt();
}