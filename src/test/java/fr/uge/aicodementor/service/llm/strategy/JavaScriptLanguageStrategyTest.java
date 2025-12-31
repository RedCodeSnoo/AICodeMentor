package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JavaScriptLanguageStrategyTest {

  private final JavaScriptLanguageStrategy strategy = new JavaScriptLanguageStrategy();

  // Vérifie que le prompt de solution interdit les exemples d'utilisation.
  @Test
  void shouldGenerateCorrectSolutionPrompt() {
    var prompt = strategy.getSolutionPrompt();
    assertTrue(prompt.contains("Node.js environment"));
    assertTrue(prompt.contains("DO NOT include usage examples"));
  }

  // Vérifie que le prompt de test demande l'utilisation de assert.deepStrictEqual.
  @Test
  void shouldGenerateCorrectTestPrompt() {
    var prompt = strategy.getTestPrompt("myFunc", 3);
    assertTrue(prompt.contains("EXACTLY 3 test functions"));
    assertTrue(prompt.contains("assert.deepStrictEqual"));
  }

  // Vérifie le nettoyage de la solution (retrait des require et logs).
  @Test
  void shouldCleanSolutionCode() {
    var code = """
            const assert = require('assert');
            function solve() { return 1; }
            // Example usage
            console.log(solve());
            // Usage
            demo();
            """;
    var cleanedCode = strategy.cleanResult(code, "SOLUTION");
    assertFalse(cleanedCode.contains("require('assert')"));
    assertFalse(cleanedCode.contains("Example usage"));
    assertFalse(cleanedCode.contains("// Usage"));
    assertTrue(cleanedCode.contains("function solve"));
  }

  // Vérifie le nettoyage de la signature (placeholders).
  @Test
  void shouldCleanSignatureCode() {
    var code = "function f() { ... } {  }";
    var cleanedCode = strategy.cleanResult(code, "SIGNATURE");

    assertTrue(cleanedCode.contains("/* code */"));
    assertTrue(cleanedCode.contains("{}"));
    assertFalse(cleanedCode.contains("..."));
  }

  // Vérifie que les balises "script" sont retirées si présentes.
  @Test
  void shouldRemoveScriptTags() {
    var code = "script function f() {}";
    var cleanedCode = strategy.cleanResult(code, "ANY");
    assertEquals("function f() {}", cleanedCode);
  }

  // Vérifie la gestion des entrées nulles.
  @Test
  void shouldHandleNullInput() {
    assertEquals("", strategy.cleanResult(null, "ANY"));
  }

  // Vérifie la génération du prompt de modification de signature.
  @Test
  void shouldGenerateSignatureModificationPrompt() {
    var context = new ExerciseContext("D", "oldSig", "S", List.of(), Language.JAVASCRIPT);
    var prompt = strategy.getModificationPrompt("SIGNATURE", context, "curr", "i");
    assertTrue(prompt.system().contains("JS Architect"));
    assertTrue(prompt.user().contains("curr"));
  }

  // Vérifie la génération du prompt de modification de solution.
  @Test
  void shouldGenerateSolutionModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "sol", List.of(), Language.JAVASCRIPT);
    var prompt = strategy.getModificationPrompt("SOLUTION", context, "content", "Optimize");

    assertTrue(prompt.system().contains("OUTPUT FULL CODE"));
    assertTrue(prompt.user().contains("Optimize"));
  }

  // Vérifie la génération du prompt de modification de test.
  @Test
  void shouldGenerateTestModificationPrompt() {
    var context = new ExerciseContext("D", "S", "Sol", List.of("t1"), Language.JAVASCRIPT);
    var prompt = strategy.getModificationPrompt("TEST", context, "t1", "fix");
    assertTrue(prompt.system().contains("QA Engineer"));
    assertTrue(prompt.user().contains("Target:"));
  }

  // Vérifie la génération du prompt d'ajout de test.
  @Test
  void shouldGenerateAddTestModificationPrompt() {
    var context = new ExerciseContext("D", "function f()", "Sol", List.of(), Language.JAVASCRIPT);
    var prompt = strategy.getModificationPrompt("ADD_TEST", context, "curr", "new case");
    assertTrue(prompt.system().contains("Write ONE new JS test"));
    assertTrue(prompt.system().contains("for 'f'"));
  }

  // Vérifie le rejet des types de modification invalides.
  @Test
  void shouldThrowExceptionForInvalidModificationType() {
    var context = new ExerciseContext("D", "S", "S", List.of(), Language.JAVASCRIPT);
    assertThrows(IllegalArgumentException.class, () ->
      strategy.getModificationPrompt("INVALID", context, "c", "i")
    );
  }

  // Vérifie le parsing des assertions brutes sans fonction englobante.
  @Test
  void shouldHandleRawAsserts() {
    var raw = """
            assert.deepStrictEqual(1,1);
            assert.deepStrictEqual(2,2);
            """;
    var parsedTests = strategy.parseTests(raw);

    assertEquals(2, parsedTests.size());
    assertTrue(parsedTests.getFirst().junitCode().contains("function test_auto_1"));
    assertTrue(parsedTests.getLast().junitCode().contains("function test_auto_2"));
  }

  // Vérifie l'ajout automatique de l'import 'assert' si manquant.
  @Test
  void shouldAddRequireAssertFallback() {
    var raw = "console.log('test');";
    var parsedTests = strategy.parseTests(raw);

    assertEquals(1, parsedTests.size());
    assertTrue(parsedTests.getFirst().junitCode().contains("require('assert')"));
  }

  // Vérifie le parsing des fonctions de test standards.
  @Test
  void shouldParseStandardTestFunctions() {
    var rawCorrect = """
            function test_1() { }
            function test_2() { }
            """;
    var parsedTests = strategy.parseTests(rawCorrect);
    assertEquals(2, parsedTests.size());
  }
}