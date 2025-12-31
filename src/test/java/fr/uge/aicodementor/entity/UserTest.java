package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

  // Vérifie la création d'un utilisateur valide et l'initialisation correcte de tous ses champs.
  @Test
  void shouldCreateValidUserWithCorrectFields() {
    var expectedEmail = "louis.dupont@uge.fr";
    var expectedFirst = "Louis";
    var expectedLast = "Dupont";

    var student = new User(expectedEmail, expectedFirst, expectedLast, Role.STUDENT);
    var teacher = new User(expectedEmail, expectedFirst, expectedLast, Role.TEACHER);

    assertNull(student.getId());
    assertEquals(expectedEmail, student.getEmail());
    assertEquals(expectedFirst, student.getFirstName());
    assertEquals(expectedLast, student.getLastName());
    assertEquals(Role.STUDENT, student.getRole());
    assertEquals(Role.TEACHER, teacher.getRole());
    assertNotNull(student.getCreatedAt());
    assertTrue(student.getCreatedExercises().isEmpty());
    assertTrue(student.getAnswers().isEmpty());
  }

  // Vérifie que le constructeur par défaut (requis par JPA) initialise bien la date et les listes.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var user = new User();

    assertNotNull(user.getCreatedAt());
    assertNotNull(user.getCreatedExercises());
    assertNotNull(user.getAnswers());
    assertTrue(user.getCreatedExercises().isEmpty());
    assertTrue(user.getAnswers().isEmpty());
  }

  // Vérifie que le constructeur rejette les paramètres nuls pour garantir la robustesse.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingUserWithNulls() {
    assertThrows(NullPointerException.class, () -> new User(null, "John", "Doe", Role.TEACHER));
    assertThrows(NullPointerException.class, () -> new User("a@a.fr", null, "Doe", Role.TEACHER));
    assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", null, Role.TEACHER));
    assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", "Doe", null));
  }

  // Vérifie l'encapsulation de la liste des exercices (doit être immuable depuis l'extérieur).
  @Test
  void shouldPreventModificationOfCreatedExercisesList() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercises = teacher.getCreatedExercises();
    var fakeExercise = new Exercise();

    assertThrows(UnsupportedOperationException.class, () -> exercises.add(fakeExercise));
  }

  // Vérifie l'encapsulation de la liste des réponses (doit être immuable depuis l'extérieur).
  @Test
  void shouldPreventModificationOfAnswersList() {
    var student = new User("student@uge.fr", "S", "X", Role.STUDENT);
    var answers = student.getAnswers();
    var fakeAnswer = new Answer();

    assertThrows(UnsupportedOperationException.class, () -> answers.add(fakeAnswer));
  }
}