package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    // Vérifie que le constructeur principal initialise correctement tous les champs et les listes vides.
    @Test
    void testCreateValidUser() {
        User user = new User("test@uge.fr", "John", "Doe", Role.STUDENT);

        assertEquals("test@uge.fr", user.getEmail());
        assertEquals("John", user.getFirstName());
        assertEquals("Doe", user.getLastName());
        assertEquals(Role.STUDENT, user.getRole());
        assertNotNull(user.getCreatedAt());
        assertTrue(user.getAnswers().isEmpty());
        assertTrue(user.getCreatedExercises().isEmpty());
    }

    // Vérifie que le constructeur vide (requis par JPA) initialise bien les listes pour éviter les NullPointerException.
    @Test
    void testNoArgConstructor() {
        User user = new User();
        assertNotNull(user.getCreatedExercises());
        assertNotNull(user.getAnswers());
    }

    // Vérifie que le constructeur refuse systématiquement les valeurs nulles (Programmation défensive).
    @Test
    void testConstructorRejectNulls() {
        assertThrows(NullPointerException.class, () -> new User(null, "John", "Doe", Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", null, "Doe", Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", null, Role.TEACHER));
        assertThrows(NullPointerException.class, () -> new User("a@a.fr", "John", "Doe", null));
    }

    // Vérifie que les setters mettent à jour les valeurs et refusent les nulls.
    @Test
    void testSettersLogicAndValidation() {
        User user = new User("test@uge.fr", "John", "Doe", Role.STUDENT);

        user.setEmail("new@uge.fr");
        user.setRole(Role.TEACHER);
        user.setFirstName("Jane");
        user.setLastName("Smith");

        assertEquals("new@uge.fr", user.getEmail());
        assertEquals(Role.TEACHER, user.getRole());
        assertEquals("Jane", user.getFirstName());

        assertThrows(NullPointerException.class, () -> user.setEmail(null));
        assertThrows(NullPointerException.class, () -> user.setRole(null));
        assertThrows(NullPointerException.class, () -> user.setFirstName(null));
        assertThrows(NullPointerException.class, () -> user.setLastName(null));
    }

    // Vérifie que la méthode interne d'ajout d'exercice fonctionne correctement.
    @Test
    void testInternalAddExercise() {
        User teacher = new User("t", "f", "l", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

        teacher.internalAddExercise(ex);

        assertEquals(1, teacher.getCreatedExercises().size());
        assertEquals(ex, teacher.getCreatedExercises().getFirst());
    }

    // Vérifie que la méthode interne d'ajout d'exercice refuse null.
    @Test
    void testInternalAddExerciseRejectNull() {
        User u = new User();
        assertThrows(NullPointerException.class, () -> u.internalAddExercise(null));
    }

    // Vérifie que la méthode interne d'ajout de réponse fonctionne correctement.
    @Test
    void testInternalAddAnswer() {
        User student = new User("s", "f", "l", Role.STUDENT);
        User prof = new User("p", "f", "l", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", prof);
        Answer answer = new Answer("code", "OK", "feed", student, ex);

        student.internalAddAnswer(answer);

        assertEquals(1, student.getAnswers().size());
        assertEquals(answer, student.getAnswers().getFirst());
    }

    // Vérifie l'encapsulation stricte : modifier la liste renvoyée par le getter ne doit PAS modifier l'état interne de l'utilisateur (Copie Défensive).
    @Test
    void testDefensiveCopyOnLists() {
        User user = new User("t", "f", "l", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", user);

        List<Exercise> copy = user.getCreatedExercises();

        copy.add(ex); // On modifie la copie

        assertTrue(user.getCreatedExercises().isEmpty()); // L'original reste vide
    }
}