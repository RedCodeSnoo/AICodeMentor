package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnswerTest {

  // Vérifie la création d'une réponse valide et l'initialisation correcte de ses champs.
  @Test
  void shouldCreateValidAnswerWithCorrectFields() {
    var student = new User("s@uge.fr", "S", "N", Role.STUDENT);
    var prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
    var exercise = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

    var code = "code";
    var status = "status";
    var feedback = "feedback";
    var answer = new Answer(code, status, feedback, student, exercise);

    assertNull(answer.getId());
    assertEquals(code, answer.getCode());
    assertEquals(status, answer.getStatus());
    assertEquals(feedback, answer.getFeedback());
    assertEquals(student, answer.getAnsweredBy());
    assertEquals(exercise, answer.getExercise());
    assertNotNull(answer.getAnsweredAt());
    assertTrue(answer.getResults().isEmpty());
  }

  // Vérifie que le constructeur par défaut initialise correctement la date et la liste des résultats.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var answer = new Answer();

    assertNull(answer.getId());
    assertNotNull(answer.getAnsweredAt());
    assertNotNull(answer.getResults());
    assertTrue(answer.getResults().isEmpty());
  }

  // Vérifie que le constructeur rejette les paramètres nuls.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingAnswerWithNulls() {
    var student = new User("s@uge.fr", "S", "N", Role.STUDENT);
    var prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
    var exercise = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

    assertThrows(NullPointerException.class, () -> new Answer(null, "S", "F", student, exercise));
    assertThrows(NullPointerException.class, () -> new Answer("C", null, "F", student, exercise));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", null, student, exercise));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", null, exercise));
    assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", student, null));
  }

  // Vérifie l'encapsulation de la liste des résultats (doit être immuable depuis l'extérieur).
  @Test
  void shouldPreventModificationOfResultsList() {
    var answer = new Answer();
    var results = answer.getResults();
    var fakeResult = new AnswerResult();

    assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
  }

  // Vérifie que la méthode interne ajoute bien le résultat pour la cohérence bidirectionnelle.
  @Test
  void shouldAddResultViaInternalMethod() {
    var student = new User("u", "f", "l", Role.STUDENT);
    var prof = new User("p", "f", "l", Role.TEACHER);
    var exercise = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", prof);
    var answer = new Answer("code", "OK", "F", student, exercise);
    var result = new AnswerResult();

    answer.internalAddResult(result);

    assertEquals(1, answer.getResults().size());
    assertTrue(answer.getResults().contains(result));
  }

  // Vérifie que la méthode interne rejette l'ajout de null.
  @Test
  void shouldThrowNullPointerExceptionWhenInternalAddingNullResult() {
    var answer = new Answer();
    assertThrows(NullPointerException.class, () -> answer.internalAddResult(null));
  }
}