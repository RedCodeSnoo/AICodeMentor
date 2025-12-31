package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnswerResultTest {

  // Vérifie la création d'un résultat valide et l'initialisation de tous les champs.
  @Test
  void shouldCreateValidAnswerResultWithCorrectFields() {
    var student = new User("u", "f", "l", Role.STUDENT);
    var prof = new User("p", "f", "l", Role.TEACHER);
    var exercise = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", prof);
    var testCase = new TestCase("Junit", 1, true, exercise);
    var answer = new Answer("StudCode", "FAIL", "F", student, exercise);

    var message = "Error";
    var hint = "hint";
    var executionTime = 50;
    var result = new AnswerResult(false, message, hint, executionTime, testCase, answer);

    assertNull(result.getId());
    assertFalse(result.isPassed());
    assertEquals(message, result.getMessage());
    assertEquals(hint, result.getHint());
    assertEquals(executionTime, result.getExecutionTimeMs());
    assertEquals(testCase, result.getTestCase());
    assertEquals(answer, result.getAnswer());
  }

  // Vérifie que le constructeur par défaut initialise correctement les valeurs primitives et les références.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var result = new AnswerResult();

    assertNull(result.getId());
    assertFalse(result.isPassed());
    assertEquals(0, result.getExecutionTimeMs());
    assertNull(result.getMessage());
    assertNull(result.getHint());
    assertNull(result.getTestCase());
    assertNull(result.getAnswer());
  }

  // Vérifie que le constructeur rejette les paramètres nuls obligatoires.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingAnswerResultWithNulls() {
    var student = new User("u", "f", "l", Role.STUDENT);
    var prof = new User("p", "f", "l", Role.TEACHER);
    var exercise = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", prof);
    var testCase = new TestCase("Junit", 1, true, exercise);
    var answer = new Answer("StudCode", "FAIL", "F", student, exercise);

    assertThrows(NullPointerException.class, () -> new AnswerResult(true, null, "H", 0, testCase, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", null, 0, testCase, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, null, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, testCase, null));
  }

  // Vérifie que le constructeur rejette des valeurs invalides (temps d'exécution négatif).
  @Test
  void shouldThrowIllegalArgumentExceptionForInvalidExecutionTime() {
    var student = new User("u", "f", "l", Role.STUDENT);
    var prof = new User("p", "f", "l", Role.TEACHER);
    var exercise = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", prof);
    var testCase = new TestCase("Junit", 1, true, exercise);
    var answer = new Answer("StudCode", "FAIL", "F", student, exercise);

    assertThrows(IllegalArgumentException.class, () -> new AnswerResult(true, "M", "H", -100, testCase, answer));
  }

  // Vérifie que la création d'un résultat met bien à jour les listes des entités parentes.
  @Test
  void shouldReflectChangesInParentEntities() {
    var student = new User("u", "f", "l", Role.STUDENT);
    var prof = new User("p", "f", "l", Role.TEACHER);
    var exercise = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", prof);
    var testCase = new TestCase("Junit", 1, true, exercise);
    var answer = new Answer("StudCode", "FAIL", "F", student, exercise);

    assertTrue(answer.getResults().isEmpty());
    assertTrue(testCase.getAnswerResults().isEmpty());

    var result = new AnswerResult(true, "M", "H", 10, testCase, answer);
    answer.internalAddResult(result);
    testCase.internalAddAnswerResult(result);

    assertEquals(1, answer.getResults().size());
    assertTrue(answer.getResults().contains(result));

    assertEquals(1, testCase.getAnswerResults().size());
    assertTrue(testCase.getAnswerResults().contains(result));
  }
}