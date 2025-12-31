package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JavaLanguageStrategyTest {

  private final JavaLanguageStrategy strategy = new JavaLanguageStrategy();

  // Vérifie que le prompt de solution spécifie bien l'environnement d'exécution Java.
  @Test
  void shouldGenerateCorrectSolutionPrompt() {
    var prompt = strategy.getSolutionPrompt();
    assertTrue(prompt.contains("JAVA EXECUTION ENVIRONMENT"));
    assertTrue(prompt.contains("Task"));
  }

  // Vérifie que le prompt de test impose l'utilisation de JUnit 5.
  @Test
  void shouldEnforceJunit5InTestPrompt() {
    var prompt = strategy.getTestPrompt("myMethod", 2);
    assertTrue(prompt.contains("junit.jupiter"));
    assertTrue(prompt.contains("EXACTLY 2 JUnit 5 test methods"));
  }

  // Vérifie la génération du prompt de modification de signature.
  @Test
  void shouldGenerateSignatureModificationPrompt() {
    var context = new ExerciseContext("Desc", "oldSig()", "sol", List.of(), Language.JAVA);
    var prompt = strategy.getModificationPrompt("SIGNATURE", context, "currentSig", "Change to int");
    assertTrue(prompt.system().contains("Modify ONLY the method signature"));
  }

  // Vérifie la génération du prompt de modification de solution.
  @Test
  void shouldGenerateSolutionModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "oldSol", List.of("test1"), Language.JAVA);
    var prompt = strategy.getModificationPrompt("SOLUTION", context, "currentSol", "Fix bug");
    assertTrue(prompt.system().contains("Update solution"));
  }

  // Vérifie la génération du prompt de modification de test.
  @Test
  void shouldGenerateTestModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "sol", List.of("test1", "test2"), Language.JAVA);
    var prompt = strategy.getModificationPrompt("TEST", context, "testToModif", "Add assert");
    assertTrue(prompt.system().contains("Modify ONE JUnit test"));
  }

  // Vérifie la génération du prompt d'ajout de test.
  @Test
  void shouldGenerateAddTestModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "sol", List.of("test1"), Language.JAVA);
    var prompt = strategy.getModificationPrompt("ADD_TEST", context, "current", "Check edge case");
    assertTrue(prompt.system().contains("Write EXACTLY ONE JUnit test"));
  }

  // Vérifie le rejet des types de modification invalides.
  @Test
  void shouldThrowExceptionForInvalidModificationType() {
    var context = new ExerciseContext("D", "S", "S", List.of(), Language.JAVA);
    assertThrows(IllegalArgumentException.class, () ->
      strategy.getModificationPrompt("X", context, "c", "i")
    );
  }

  // Vérifie le nettoyage du code de test (suppression imports/package).
  @Test
  void shouldCleanTestCode() {
    var code = """
                package fr.uge;
                import java.util.*;
                ExerciseRunner.solution();
                """;
    var cleanedCode = strategy.cleanResult(code, "TEST");
    assertFalse(cleanedCode.contains("package"));
    assertFalse(cleanedCode.contains("import"));
    assertFalse(cleanedCode.contains("ExerciseRunner."));
    assertTrue(cleanedCode.contains("solution();"));
  }

  // Vérifie le nettoyage pour l'ajout de test.
  @Test
  void shouldCleanAddTestCode() {
    var code = "import a; ExerciseRunner.f();";
    var cleanedCode = strategy.cleanResult(code, "ADD_TEST");
    assertFalse(cleanedCode.contains("import"));
    assertFalse(cleanedCode.contains("ExerciseRunner."));
  }

  // Vérifie la gestion des entrées nulles dans le nettoyeur.
  @Test
  void shouldHandleNullInputInCleaner() {
    assertEquals("", strategy.cleanResult(null, "T"));
  }

  // Vérifie le découpage correct des méthodes de test générées.
  @Test
  void shouldSplitTestsCorrectly() {
    var generatedTests = """
            @Test
            void testOne() { assertEquals(1, 1); }
            @Test
            void testTwo() { assertEquals(2, 2); }
            """;
    var results = strategy.parseTests(generatedTests);
    assertEquals(2, results.size());
    assertTrue(results.getFirst().junitCode().contains("@Test"));
  }

  // Vérifie le remplacement des assertions mot-clé par les méthodes JUnit.
  @Test
  void shouldReplaceAssertKeyword() {
    var code = """
              @Test void t() {
                  assert x == y;
                  assert ok;
              }
              """;
    var parsedCode = strategy.parseTests(code).getFirst().junitCode();
    assertTrue(parsedCode.contains("assertEquals(y, x);"));
    assertTrue(parsedCode.contains("assertTrue(ok);"));
  }

  // Vérifie l'ajout automatique de l'accolade fermante manquante.
  @Test
  void shouldBalanceBraces() {
    var code = """
              @Test void t() {
                  call();
              """; // Manque }
    var parsedCode = strategy.parseTests(code).getFirst().junitCode();
    assertTrue(parsedCode.endsWith("}"), "Doit ajouter l'accolade manquante");
  }

  // Vérifie que le code brut est enveloppé dans une méthode de test si nécessaire.
  @Test
  void shouldWrapRawCodeInTest() {
    var code = "void myTest() { }";
    var results = strategy.parseTests(code);
    assertEquals(1, results.size());
    assertTrue(results.getFirst().junitCode().contains("@Test"));
  }

  // Vérifie que les méthodes statiques utilitaires sont ignorées lors du parsing.
  @Test
  void shouldIgnoreStaticHelpers() {
    var code = """
              @Test void t1() {}
              static void helper() {}
              """;
    var results = strategy.parseTests(code);
    assertEquals(1, results.size());
    assertTrue(results.getFirst().junitCode().contains("t1"));
  }

  // Vérifie que la classe englobante est retirée pour ne garder que les méthodes.
  @Test
  void shouldRemoveClassWrapper() {
    var code = """
              class Tests {
                  @Test void t() {}
              }
              """;
    var results = strategy.parseTests(code);
    assertFalse(results.isEmpty());
    assertFalse(results.getFirst().junitCode().contains("class Tests"));
  }

  // Vérifie le retour d'une liste vide pour une entrée nulle.
  @Test
  void shouldReturnEmptyListForNullInput() {
    assertTrue(strategy.parseTests(null).isEmpty());
  }
}