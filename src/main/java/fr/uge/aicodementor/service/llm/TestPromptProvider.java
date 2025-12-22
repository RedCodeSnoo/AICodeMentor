package fr.uge.aicodementor.service.llm;

@FunctionalInterface
public interface TestPromptProvider {
  String getTestPrompt(String functionName, int count);
}