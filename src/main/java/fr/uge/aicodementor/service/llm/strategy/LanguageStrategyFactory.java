package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.entity.Language;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class LanguageStrategyFactory {

  @Inject
  JavaLanguageStrategy javaStrategy;
  @Inject
  PythonLanguageStrategy pythonStrategy;
  @Inject
  JavaScriptLanguageStrategy javascriptStrategy;
  @Inject
  CLanguageStrategy cStrategy;

  public LanguageStrategy get(Language lang) {
    var impl = switch (lang) {
      case JAVA -> javaStrategy;
      case PYTHON -> pythonStrategy;
      case JAVASCRIPT -> javascriptStrategy;
      case C -> cStrategy;
    };
    return new LanguageStrategy(impl, impl, impl, impl, impl);
  }
}