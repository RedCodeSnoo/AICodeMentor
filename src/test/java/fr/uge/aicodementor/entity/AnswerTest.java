package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnswerTest {

  // Teste la création d'une réponse valide et vérifie l'initialisation des champs
  @Test
  void testCreateValidAnswer() {
    var student = new User("s@uge.fr", "S", "N", Role.STUDENT);
    var prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
    var ex = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

    var code = "code";
    var status = "status";
    var feedback = "feedback";
    var answer = new Answer(code, status, feedback, student, ex);

    assertNull(answer.getId());
    assertEquals(code, answer.getCode());
    assertEquals(status, answer.getStatus());
    assertEquals(feedback, answer.getFeedback());
    assertEquals(student, answer.getAnsweredBy());
    assertEquals(ex, answer.getExercise());
    assertNotNull(answer.getAnsweredAt());
    assertTrue(answer.getResults().isEmpty());
  }

  // Teste le constructeur par défaut (requis par JPA)
  @Test
  void testDefaultConstructor() {
    var answer = new Answer();

    assertNull(answer.getId());
    assertNotNull(answer.getAnsweredAt());
    assertNotNull(answer.getResults());
    assertTrue(answer.getResults().isEmpty());
  }

  // Teste que le constructeur rejette les paramètres nuls
  @Test
  void testConstructorRejectNulls() {
    var student = new User("s@uge.fr", "S", "N", Role.STUDENT);
    var prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
    var ex = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

    assertThrows(NullPointerException.class, () -> new Answer(null, "S", "F", student, ex));
    assertThrows(NullPointerException.class, () -> new Answer("C", null, "F", student, ex));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", null, student, ex));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", null, ex));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", student, null));
  }

  // Teste l'encapsulation de la liste des résultats (doit être immuable)
  @Test
  void testResultsEncapsulation() {
    var answer = new Answer();
    var results = answer.getResults();
    var fakeResult = new AnswerResult();

    // Vérifie qu'on ne peut pas modifier la liste de l'extérieur
    assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
  }

  // Teste la méthode interne utilisée pour la cohérence bidirectionnelle
  @Test
  void testInternalAddResult() {
    var u = new User("u", "f", "l", Role.STUDENT);
    var p = new User("p", "f", "l", Role.TEACHER);
    var e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
    var answer = new Answer("code", "OK", "F", u, e);

    // On simule l'ajout via la méthode interne (normalement fait par AnswerResult)
    var result = new AnswerResult();

    answer.internalAddResult(result);

    assertEquals(1, answer.getResults().size());
    assertTrue(answer.getResults().contains(result));
  }

  // Teste que la méthode interne rejette null
  @Test
  void testInternalAddResultRejectNull() {
    var answer = new Answer();
    assertThrows(NullPointerException.class, () -> answer.internalAddResult(null));
  }
}