package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PythonLanguageStrategyTest {

  private final PythonLanguageStrategy strategy = new PythonLanguageStrategy();

  // Vérifie que le prompt de solution interdit le bloc 'if __name__'.
  @Test
  void shouldGenerateCorrectSolutionPrompt() {
    var prompt = strategy.getSolutionPrompt();
    assertTrue(prompt.contains("PYTHON EXECUTION ENVIRONMENT"));
    assertTrue(prompt.contains("DO NOT write 'if __name__"));
  }

  // Vérifie que le prompt de test demande des tests autonomes.
  @Test
  void shouldGenerateCorrectTestPrompt() {
    var prompt = strategy.getTestPrompt("my_func", 2);
    assertTrue(prompt.contains("EXACTLY 2 standalone Python test"));
    assertTrue(prompt.contains("assert_eq(actual, expected)"));
  }

  // Vérifie la suppression du garde 'if __name__' dans la solution.
  @Test
  void shouldRemoveMainGuardFromSolution() {
    var code = """
            def solve(x): return x
            if __name__ == "__main__":
                print(solve(2))
            """;
    var cleanedCode = strategy.cleanResult(code, "SOLUTION");
    assertTrue(cleanedCode.contains("def solve(x):"));
    assertFalse(cleanedCode.contains("if __name__"));
  }

  // Vérifie la suppression des fonctions de test si elles sont présentes dans la solution.
  @Test
  void shouldRemoveTestsFromSolution() {
    var code = """
            def f(): pass
            def test_f(): pass
            """;
    var cleanedCode = strategy.cleanResult(code, "SOLUTION");
    assertTrue(cleanedCode.contains("def f():"));
    assertFalse(cleanedCode.contains("def test_f"));
  }

  // Vérifie le nettoyage basique des autres types de code.
  @Test
  void shouldCleanOtherCodeTypes() {
    var code = "```python\ncode\n```";
    var cleanedCode = strategy.cleanResult(code, "TEST");
    assertEquals("code", cleanedCode);
  }

  // Vérifie la gestion des entrées nulles.
  @Test
  void shouldHandleNullInput() {
    assertEquals("", strategy.cleanResult(null, "SOL"));
  }

  // Vérifie la génération du prompt de modification de signature.
  @Test
  void shouldGenerateSignatureModificationPrompt() {
    var context = new ExerciseContext("Desc", "def f():", "sol", List.of(), Language.PYTHON);
    var prompt = strategy.getModificationPrompt("SIGNATURE", context, "curr", "Rename to g");
    assertTrue(prompt.system().contains("Modify ONLY the API signature"));
  }

  // Vérifie la génération du prompt de modification de solution.
  @Test
  void shouldGenerateSolutionModificationPrompt() {
    var context = new ExerciseContext("D", "S", "OldSol", List.of("t1"), Language.PYTHON);
    var prompt = strategy.getModificationPrompt("SOLUTION", context, "Curr", "Fix");
    assertTrue(prompt.system().contains("Update the Python solution"));
    assertTrue(prompt.user().contains("Existing Tests:"));
  }

  // Vérifie la génération du prompt de modification de test.
  @Test
  void shouldGenerateTestModificationPrompt() {
    var context = new ExerciseContext("D", "S", "Sol", List.of("t1", "t2"), Language.PYTHON);
    var prompt = strategy.getModificationPrompt("TEST", context, "t1", "Modif");
    assertTrue(prompt.system().contains("Modify a single Python test"));
    assertTrue(prompt.user().contains("Target:"));
  }

  // Vérifie la génération du prompt d'ajout de test.
  @Test
  void shouldGenerateAddTestModificationPrompt() {
    var context = new ExerciseContext("Desc", "def f():", "sol", List.of("test_1"), Language.PYTHON);
    var prompt = strategy.getModificationPrompt("ADD_TEST", context, "curr", "Add test 2");

    assertTrue(prompt.system().contains("Write EXACTLY ONE new Python test"));
    assertTrue(prompt.system().contains("for function 'f'"));
  }

  // Vérifie le rejet des types de modification invalides.
  @Test
  void shouldThrowExceptionForInvalidModificationType() {
    var context = new ExerciseContext("D", "S", "S", List.of(), Language.PYTHON);
    assertThrows(IllegalArgumentException.class, () ->
      strategy.getModificationPrompt("O", context, "c", "i")
    );
  }

  // Vérifie le découpage des fonctions de test Python.
  @Test
  void shouldSplitTestFunctions() {
    var code = """
            def test_one(): assert_eq(1, 1)
            def test_two(): assert_eq(2, 2)
            """;
    var parsedTests = strategy.parseTests(code);
    assertEquals(2, parsedTests.size());
    assertTrue(parsedTests.getFirst().junitCode().startsWith("def test_one"));
  }

  // Vérifie le comportement de repli pour un code ne contenant pas de fonction.
  @Test
  void shouldHandleFallbackParsing() {
    var code = "print('hello')";
    var parsedTests = strategy.parseTests(code);
    assertEquals(1, parsedTests.size());
    assertEquals("print('hello')", parsedTests.getFirst().junitCode());
  }

  // Vérifie le retour d'une liste vide pour une entrée nulle.
  @Test
  void shouldReturnEmptyListForNullInput() {
    assertTrue(strategy.parseTests(null).isEmpty());
  }
}