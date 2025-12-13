package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    // Teste la création d'un utilisateur valide et l'initialisation correcte de tous ses champs
    @Test
    void testCreateValidUser() {
        User user = new User("test@uge.fr", "John", "Doe", Role.STUDENT);

        assertNull(user.getId());
        assertEquals("test@uge.fr", user.getEmail());
        assertEquals("John", user.getFirstName());
        assertEquals("Doe", user.getLastName());
        assertEquals(Role.STUDENT, user.getRole());
        assertNotNull(user.getCreatedAt());
        assertTrue(user.getCreatedExercises().isEmpty());
        assertTrue(user.getAnswers().isEmpty());
    }

    // Teste que le constructeur par défaut (requis par JPA) initialise bien la date et les listes
    @Test
    void testDefaultConstructor() {
        User user = new User();

        assertNotNull(user.getCreatedAt());
        assertNotNull(user.getCreatedExercises());
        assertNotNull(user.getAnswers());
        assertTrue(user.getCreatedExercises().isEmpty());
        assertTrue(user.getAnswers().isEmpty());
    }

    // Teste que le constructeur rejette les paramètres nuls (Fail-fast)
    @Test
    void testConstructorRejectNulls() {
        assertThrows(NullPointerException.class, () -> new User(null, "John", "Doe", Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", null, "Doe", Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", null, Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", "Doe", null));
    }

    // Teste l'encapsulation de la liste des exercices (doit être immuable)
    @Test
    void testCreatedExercisesEncapsulation() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        List<Exercise> exercises = teacher.getCreatedExercises();
        Exercise fakeExercise = new Exercise();

        assertThrows(UnsupportedOperationException.class, () -> exercises.add(fakeExercise));
    }

    // Teste l'encapsulation de la liste des réponses (doit être immuable)
    @Test
    void testAnswersEncapsulation() {
        User student = new User("student@uge.fr", "S", "X", Role.STUDENT);
        List<Answer> answers = student.getAnswers();
        Answer fakeAnswer = new Answer();

        assertThrows(UnsupportedOperationException.class, () -> answers.add(fakeAnswer));
    }
}