package fr.uge.aicodementor.service.llm;

public interface LanguageStrategy extends
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {
}