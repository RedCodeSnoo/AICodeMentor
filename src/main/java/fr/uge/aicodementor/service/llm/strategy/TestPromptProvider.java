package fr.uge.aicodementor.service.llm.strategy;

@FunctionalInterface
public interface TestPromptProvider {
  String getTestPrompt(String functionName, int count);
}