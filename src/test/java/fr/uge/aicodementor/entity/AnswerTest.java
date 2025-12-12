package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AnswerTest {

    // Vérifie la création d'une réponse avec initialisation automatique de la date.
    @Test
    void testCreateValidAnswer() {
        User student = new User("s@uge.fr", "S", "N", Role.STUDENT);
        User prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
        Exercise ex = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

        Answer answer = new Answer("return 0;", "PENDING", "", student, ex);

        assertEquals("return 0;", answer.getCode());
        assertEquals("PENDING", answer.getStatus());
        assertEquals("", answer.getFeedback());
        assertEquals(student, answer.getAnsweredBy());
        assertEquals(ex, answer.getExercise());
        assertNotNull(answer.getAnsweredAt());
        assertTrue(answer.getResults().isEmpty());
    }

    // Vérifie que le constructeur JPA initialise bien la liste des résultats.
    @Test
    void testNoArgConstructor() {
        Answer answer = new Answer();
        assertNull(answer.getCode());
        assertNotNull(answer.getResults());
    }

    // Vérifie que tous les paramètres obligatoires du constructeur sont contrôlés.
    @Test
    void testConstructorRejectNulls() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);

        assertThrows(NullPointerException.class, () -> new Answer(null, "S", "F", u, e));
        assertThrows(NullPointerException.class, () -> new Answer("C", null, "F", u, e));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", null, u, e));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", null, e));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", u, null));
    }

    // Vérifie que les setters rejettent les valeurs nulles.
    @Test
    void testSettersRejectNull() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        Answer answer = new Answer("C", "S", "F", u, e);

        assertThrows(NullPointerException.class, () -> answer.setStatus(null));
        assertThrows(NullPointerException.class, () -> answer.setFeedback(null));
    }

    // Vérifie la méthode interne utilisée pour lier les résultats de tests.
    @Test
    void testInternalAddResult() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        TestCase tc = new TestCase("code", 1, true, e);
        Answer answer = new Answer("code", "OK", "F", u, e);

        AnswerResult result = new AnswerResult(true, "Msg", "Hint", 100, tc, answer);

        assertEquals(1, answer.getResults().size());
        assertEquals(result, answer.getResults().getFirst());
    }

    // Vérifie l'encapsulation (Copie Défensive) de la liste des résultats.
    @Test
    void testResultsDefensiveCopy() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        Answer answer = new Answer("code", "OK", "F", u, e);

        List<AnswerResult> copy = answer.getResults();
        copy.add(null); // Modification de la copie locale

        assertTrue(answer.getResults().isEmpty()); // L'original dans l'Answer reste vide
    }
}