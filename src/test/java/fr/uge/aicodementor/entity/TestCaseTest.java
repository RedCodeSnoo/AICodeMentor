package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TestCaseTest {

  // Teste la création d'un TestCase valide et vérifie l'initialisation des champs simples et des relations
  @Test
  void testCreateValidTestCase() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
    var ar = new AnswerResult();

    var code = "@Test void t() {}";
    var index = 1;
    var visible = true;
    var tc = new TestCase(code, index, visible, ex);

    assertNull(tc.getId()); // ID null avant persistence
    assertEquals(code, tc.getJunitCode());
    assertEquals(index, tc.getOrderIndex());
    assertTrue(tc.isVisible());
    assertEquals(ex, tc.getExercise());
    assertTrue(tc.getAnswerResults().isEmpty());
  }

  // Teste le constructeur par défaut requis par JPA pour s'assurer qu'il ne plante pas
  @Test
  void testDefaultConstructor() {
    var tc = new TestCase();

    assertNull(tc.getId());
    assertNull(tc.getJunitCode());
    assertNull(tc.getExercise());
    assertNotNull(tc.getAnswerResults()); // La liste doit être initialisée
    assertTrue(tc.getAnswerResults().isEmpty());
  }

  // Teste que le constructeur rejette les paramètres nuls pour garantir la robustesse
  @Test
  void testConstructorRejectNulls() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

    assertThrows(NullPointerException.class, () -> new TestCase(null, 1, true, ex));
    assertThrows(NullPointerException.class, () -> new TestCase("code", 1, true, null));
  }

  // Teste l'encapsulation de la liste des résultats (doit être immuable depuis l'extérieur)
  @Test
  void testAnswerResultsEncapsulation() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
    var tc = new TestCase("code", 1, true, ex);

    var results = tc.getAnswerResults();
    var fakeResult = new AnswerResult();

    // Lambda expression pour vérifier que l'ajout est interdit
    assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
  }

  // Teste la méthode package-private utilisée par AnswerResult pour la cohérence bidirectionnelle
  @Test
  void testInternalAddAnswerResult() {
    var prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
    var tc = new TestCase("code", 1, true, ex);
    var res = new AnswerResult();

    // On vérifie que la méthode ajoute bien l'élément à la liste interne
    tc.internalAddAnswerResult(res);

    assertEquals(1, tc.getAnswerResults().size());
    assertTrue(tc.getAnswerResults().contains(res));
  }

  // Teste que la méthode interne rejette les nulls
  @Test
  void testInternalAddRejectNull() {
    var tc = new TestCase();
    assertThrows(NullPointerException.class, () -> tc.internalAddAnswerResult(null));
  }
}