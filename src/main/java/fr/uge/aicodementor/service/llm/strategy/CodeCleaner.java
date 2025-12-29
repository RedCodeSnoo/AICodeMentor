package fr.uge.aicodementor.service.llm.strategy;

@FunctionalInterface
public interface CodeCleaner {
  String cleanResult(String code, String type);
}