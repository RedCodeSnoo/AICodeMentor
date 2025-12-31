package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CLanguageStrategyTest {

  private final CLanguageStrategy strategy = new CLanguageStrategy();

  // Vérifie que le prompt de solution pour le C contient les directives spécifiques (structs, C11).
  @Test
  void shouldGenerateCorrectSolutionPrompt() {
    var prompt = strategy.getSolutionPrompt();
    assertTrue(prompt.contains("typedef struct"), "Doit mentionner les structs");
    assertTrue(prompt.contains("Standard C11"), "Doit spécifier C11");
    assertTrue(prompt.contains("OUTPUT:"), "Doit spécifier l'output");
  }

  // Vérifie que le prompt de test demande le bon nombre de fonctions et l'usage de assert_eq.
  @Test
  void shouldGenerateCorrectTestPrompt() {
    var prompt = strategy.getTestPrompt("myFunc", 5);
    assertTrue(prompt.contains("EXACTLY 5 C test functions"), "Doit demander le bon nombre");
    assertTrue(prompt.contains("assert_eq"), "Doit mentionner assert_eq");
  }

  // Vérifie le nettoyage du code solution (suppression des includes/main, remplacement des placeholders).
  @Test
  void shouldCleanSolutionCode() {
    var dirtyCode = """
            #include <stdio.h>
            typedef struct { int x; } Point;
            void solve() { ... }
            int main() { return 0; }
            """;
    var cleanedCode = strategy.cleanResult(dirtyCode, "SOLUTION");

    assertFalse(cleanedCode.contains("#include"), "Doit retirer les includes");
    assertFalse(cleanedCode.contains("int main"), "Doit retirer le main");
    assertTrue(cleanedCode.contains("typedef struct"), "Garde les typedef");
    assertTrue(cleanedCode.contains("/* code */"), "Remplace ... par commentaire");
  }

  // Vérifie que le nettoyage de la signature remplace aussi les placeholders.
  @Test
  void shouldCleanSignatureCode() {
    var code = "void f() { ... }";
    var cleanedCode = strategy.cleanResult(code, "SIGNATURE");
    assertTrue(cleanedCode.contains("/* code */"));
  }

  // Vérifie que le nettoyage par défaut retire simplement les balises Markdown.
  @Test
  void shouldCleanOtherCodeTypes() {
    var code = "```c\nvoid test() {}\n```";
    var cleanedCode = strategy.cleanResult(code, "TEST");
    assertEquals("void test() {}", cleanedCode);
  }

  // Vérifie que le nettoyeur gère les entrées nulles sans planter.
  @Test
  void shouldHandleNullInputInCleaner() {
    assertEquals("", strategy.cleanResult(null, "ANY"));
  }

  // Vérifie la génération du prompt de modification pour la signature.
  @Test
  void shouldGenerateSignatureModificationPrompt() {
    var context = new ExerciseContext("Desc", "oldSig", "sol", List.of(), Language.C);
    var prompt = strategy.getModificationPrompt("SIGNATURE", context, "curr", "Instr");

    assertTrue(prompt.system().contains("Role: C Architect"));
    assertTrue(prompt.user().contains("Current Signature:"));
    assertTrue(prompt.user().contains("curr"));
  }

  // Vérifie la génération du prompt de modification pour la solution.
  @Test
  void shouldGenerateSolutionModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "oldSol", List.of("t1"), Language.C);
    var prompt = strategy.getModificationPrompt("SOLUTION", context, "currSol", "Fix bug");

    assertTrue(prompt.system().contains("Update the C solution"));
    assertTrue(prompt.user().contains("Current Solution:"));
    assertTrue(prompt.user().contains("currSol"));
  }

  // Vérifie la génération du prompt de modification pour un test existant.
  @Test
  void shouldGenerateTestModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "sol", List.of("void test1(){}"), Language.C);
    var prompt = strategy.getModificationPrompt("TEST", context, "void test1(){}", "Fix assert");

    assertTrue(prompt.system().contains("STRICT C MODE"));
    assertTrue(prompt.user().contains("Fix assert"));
  }

  // Vérifie la génération du prompt pour l'ajout d'un nouveau test.
  @Test
  void shouldGenerateAddTestModificationPrompt() {
    var context = new ExerciseContext("Desc", "sig", "sol", List.of("t1"), Language.C);
    var prompt = strategy.getModificationPrompt("ADD_TEST", context, "curr", "Add edge case");

    assertTrue(prompt.system().contains("Write EXACTLY ONE new test"));
    assertTrue(prompt.user().contains("Add edge case"));
  }

  // Vérifie que le système rejette un type de modification inconnu.
  @Test
  void shouldThrowExceptionForInvalidModificationType() {
    var context = new ExerciseContext("D", "S", "S", List.of(), Language.C);
    assertThrows(IllegalArgumentException.class, () ->
      strategy.getModificationPrompt("UNKNOWN", context, "c", "i")
    );
  }

  // Vérifie le parsing de plusieurs fonctions de test C.
  @Test
  void shouldParseMultipleTestsCorrectly() {
    var rawTests = """
            void test_basic() { assert_eq(1, 1); }
            void test_complex() { assert_eq(2, 2); }
            """;
    var parsedTests = strategy.parseTests(rawTests);

    assertEquals(2, parsedTests.size());
    assertTrue(parsedTests.getFirst().junitCode().contains("test_basic"));
  }

  // Vérifie le parsing d'une fonction unique même si elle ne respecte pas le format standard.
  @Test
  void shouldParseSingleTestWithNoKeyword() {
    var raw = "assert_eq(1,1);";
    var parsedTests = strategy.parseTests(raw);

    assertEquals(1, parsedTests.size());
    assertEquals("assert_eq(1,1);", parsedTests.getFirst().junitCode());
  }

  // Vérifie que le parser retourne une liste vide pour une entrée vide.
  @Test
  void shouldReturnEmptyListForEmptyInput() {
    var parsedTests = strategy.parseTests("   ");
    assertTrue(parsedTests.isEmpty());
  }
}