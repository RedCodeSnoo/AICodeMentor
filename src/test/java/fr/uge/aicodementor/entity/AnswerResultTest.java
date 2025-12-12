package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnswerResultTest {

    // Vérifie la création correcte d'un résultat de test.
    @Test
    void testCreateValidResult() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        TestCase tc = new TestCase("Junit", 1, true, e);
        Answer answer = new Answer("StudCode", "FAIL", "F", u, e);

        AnswerResult res = new AnswerResult(false, "Error", "Hint", 50, tc, answer);

        assertFalse(res.isPassed());
        assertEquals("Error", res.getMessage());
        assertEquals("Hint", res.getHint());
        assertEquals(50, res.getExecutionTimeMs());
        assertEquals(tc, res.getTestCase());
        assertEquals(answer, res.getAnswer());
        assertNull(res.getId());
    }

    // Vérifie l'initialisation par défaut du constructeur JPA.
    @Test
    void testNoArgConstructor() {
        AnswerResult res = new AnswerResult();
        assertNull(res.getMessage());
        assertFalse(res.isPassed());
        assertEquals(0, res.getExecutionTimeMs());
    }

    // Vérifie la robustesse du constructeur face aux nulls.
    @Test
    void testConstructorRejectNulls() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        TestCase tc = new TestCase("Junit", 1, true, e);
        Answer answer = new Answer("StudCode", "FAIL", "F", u, e);

        assertThrows(NullPointerException.class, () -> new AnswerResult(true, null, "H", 0, tc, answer));
        assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", null, 0, tc, answer));
        assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, null, answer));
        assertThrows(NullPointerException.class, () -> new AnswerResult(true, "M", "H", 0, tc, null));
    }

    // Vérifie l'effet de bord critique : créer un AnswerResult doit l'ajouter à la liste de l'Answer parent.
    @Test
    void testSideEffectOnAnswer() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        TestCase tc = new TestCase("Junit", 1, true, e);
        Answer answer = new Answer("StudCode", "FAIL", "F", u, e);

        assertTrue(answer.getResults().isEmpty());

        AnswerResult res = new AnswerResult(true, "M", "H", 10, tc, answer);

        assertEquals(1, answer.getResults().size());
        assertTrue(answer.getResults().contains(res));
    }
}