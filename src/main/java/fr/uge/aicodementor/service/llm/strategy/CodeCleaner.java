package fr.uge.aicodementor.service.llm.strategy;

@FunctionalInterface
public interface CodeCleaner {

  String cleanResult(String code, String type);

  default String cleanWrapper(String c) {
    if (c != null && c.contains("class ") && c.contains("public") && c.indexOf('{') < c.lastIndexOf('}')) {
      return c.substring(c.indexOf('{') + 1, c.lastIndexOf('}')).trim();
    }
    return c == null ? "" : c;
  }
}