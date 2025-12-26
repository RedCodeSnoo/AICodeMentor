package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnswerResultTest {

  // Teste la création d'un résultat valide et vérifie l'initialisation de tous les champs
  @Test
  void testCreateValidResult() {
    var u = new User("u", "f", "l", Role.STUDENT);
    var p = new User("p", "f", "l", Role.TEACHER);
    var e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
    var tc = new TestCase("Junit", 1, true, e);
    var answer = new Answer("StudCode", "FAIL", "F", u, e);

    var message = "Error";
    var hint = "hint";
    var time = 50;
    var res = new AnswerResult(false, message, hint, time, tc, answer);

    assertNull(res.getId()); // ID null avant persistence
    assertFalse(res.isPassed());
    assertEquals(message, res.getMessage());
    assertEquals(hint, res.getHint());
    assertEquals(time, res.getExecutionTimeMs());
    assertEquals(tc, res.getTestCase());
    assertEquals(answer, res.getAnswer());
  }

  // Teste le constructeur par défaut (requis par JPA)
  @Test
  void testDefaultConstructor() {
    var res = new AnswerResult();

    assertNull(res.getId());
    assertFalse(res.isPassed()); // valeur par défaut boolean
    assertEquals(0, res.getExecutionTimeMs()); // valeur par défaut int
    assertNull(res.getMessage());
    assertNull(res.getHint());
    assertNull(res.getTestCase());
    assertNull(res.getAnswer());
  }

  // Teste que le constructeur rejette les paramètres nuls pour garantir l'intégrité
  @Test
  void testConstructorRejectNulls() {
    var u = new User("u", "f", "l", Role.STUDENT);
    var p = new User("p", "f", "l", Role.TEACHER);
    var e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
    var tc = new TestCase("Junit", 1, true, e);
    var answer = new Answer("StudCode", "FAIL", "F", u, e);

    assertThrows(NullPointerException.class, () -> new AnswerResult(true, null, "H", 0, tc, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", null, 0, tc, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, null, answer));
    assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, tc, null));
  }

  @Test
  void testConstructorRejectInvalidValues() {
    var u = new User("u", "f", "l", Role.STUDENT);
    var p = new User("p", "f", "l", Role.TEACHER);
    var e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
    var tc = new TestCase("Junit", 1, true, e);
    var answer = new Answer("StudCode", "FAIL", "F", u, e);

    // Test spécifique pour les règles métier (temps négatif, etc.)
    assertThrows(IllegalArgumentException.class, () -> new AnswerResult(true, "M", "H", -100, tc, answer));
  }

  // Teste les effets de bord sur les entités parentes (Answer et TestCase)
  // Le constructeur doit automatiquement ajouter ce résultat aux listes des parents
  @Test
  void testSideEffectsOnParents() {
    var u = new User("u", "f", "l", Role.STUDENT);
    var p = new User("p", "f", "l", Role.TEACHER);
    var e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
    var tc = new TestCase("Junit", 1, true, e);
    var answer = new Answer("StudCode", "FAIL", "F", u, e);

    // Vérifie que les listes sont vides au départ
    assertTrue(answer.getResults().isEmpty());
    assertTrue(tc.getAnswerResults().isEmpty());

    var res = new AnswerResult(true, "M", "H", 10, tc, answer);

    // Vérifie que le résultat a été ajouté à la réponse parente
    assertEquals(1, answer.getResults().size());
    assertTrue(answer.getResults().contains(res));

    // Vérifie que le résultat a été ajouté au test case parent
    assertEquals(1, tc.getAnswerResults().size());
    assertTrue(tc.getAnswerResults().contains(res));
  }
}