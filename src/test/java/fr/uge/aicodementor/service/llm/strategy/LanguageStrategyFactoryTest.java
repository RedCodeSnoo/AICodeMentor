package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.enums.Language;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
class LanguageStrategyFactoryTest {

  @Inject
  LanguageStrategyFactory factory;

  // Vérifie que la factory retourne bien une stratégie valide pour chaque langage supporté.
  @Test
  void shouldRetrieveStrategyForEveryLanguage() {
    assertNotNull(factory.get(Language.JAVA));
    assertNotNull(factory.get(Language.PYTHON));
    assertNotNull(factory.get(Language.JAVASCRIPT));
    assertNotNull(factory.get(Language.C));
  }

  // Vérifie que les stratégies retournées sont complètes (tous les composants initialisés).
  @Test
  void shouldEnsureStrategyHasAllComponents() {
    var strategy = factory.get(Language.JAVA);
    assertNotNull(strategy.solutionProvider());
    assertNotNull(strategy.testProvider());
    assertNotNull(strategy.parser());
    assertNotNull(strategy.modifier());
    assertNotNull(strategy.cleaner());
  }
}