package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TestCaseTest {

  // Vérifie la création d'un TestCase valide et l'initialisation des champs simples et des relations.
  @Test
  void shouldCreateValidTestCaseWithCorrectFields() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

    var code = "@Test void t() {}";
    var index = 1;
    var visible = true;
    var testCase = new TestCase(code, index, visible, exercise);

    assertNull(testCase.getId());
    assertEquals(code, testCase.getJunitCode());
    assertEquals(index, testCase.getOrderIndex());
    assertTrue(testCase.isVisible());
    assertEquals(exercise, testCase.getExercise());
    assertTrue(testCase.getAnswerResults().isEmpty());
  }

  // Vérifie que le constructeur par défaut initialise correctement la liste des résultats.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var testCase = new TestCase();

    assertNull(testCase.getId());
    assertNull(testCase.getJunitCode());
    assertNull(testCase.getExercise());
    assertNotNull(testCase.getAnswerResults());
    assertTrue(testCase.getAnswerResults().isEmpty());
  }

  // Vérifie que le constructeur rejette les paramètres nuls.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingTestCaseWithNulls() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

    assertThrows(NullPointerException.class, () -> new TestCase(null, 1, true, exercise));
    assertThrows(NullPointerException.class, () -> new TestCase("code", 1, true, null));
  }

  // Vérifie l'encapsulation de la liste des résultats (doit être immuable depuis l'extérieur).
  @Test
  void shouldPreventModificationOfAnswerResultsList() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
    var testCase = new TestCase("code", 1, true, exercise);

    var results = testCase.getAnswerResults();
    var fakeResult = new AnswerResult();

    assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
  }

  // Vérifie que la méthode interne ajoute bien l'élément pour maintenir la cohérence bidirectionnelle.
  @Test
  void shouldAddAnswerResultViaInternalMethod() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
    var testCase = new TestCase("code", 1, true, exercise);
    var result = new AnswerResult();

    testCase.internalAddAnswerResult(result);

    assertEquals(1, testCase.getAnswerResults().size());
    assertTrue(testCase.getAnswerResults().contains(result));
  }

  // Vérifie que la méthode interne rejette l'ajout de null.
  @Test
  void shouldThrowNullPointerExceptionWhenInternalAddingNullResult() {
    var testCase = new TestCase();
    assertThrows(NullPointerException.class, () -> testCase.internalAddAnswerResult(null));
  }
}