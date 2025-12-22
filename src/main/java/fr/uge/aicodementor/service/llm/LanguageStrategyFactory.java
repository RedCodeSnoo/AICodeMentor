package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.entity.Language;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class LanguageStrategyFactory {

  @Inject
  JavaLanguageStrategy javaStrategy;
  @Inject
  PythonLanguageStrategy pythonStrategy;

  public LanguageStrategy get(Language lang) {
    return switch (lang) {
      case JAVA -> javaStrategy;
      case PYTHON -> pythonStrategy;
      default -> javaStrategy;
    };
  }
}