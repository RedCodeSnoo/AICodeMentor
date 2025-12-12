package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TestCaseTest {

    // Vérifie la création valide d'un TestCase avec tous ses champs.
    @Test
    void testCreateValidTestCase() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

        TestCase tc = new TestCase("@Test void t() {}", 1, true, ex);

        assertEquals("@Test void t() {}", tc.getJunitCode());
        assertEquals(1, tc.getOrderIndex());
        assertTrue(tc.isVisible());
        assertEquals(ex, tc.getExercise());
        assertTrue(tc.getAnswerResults().isEmpty());
    }

    // Vérifie que le constructeur vide JPA initialise correctement la liste des résultats.
    @Test
    void testNoArgConstructor() {
        TestCase tc = new TestCase();
        assertNull(tc.getJunitCode());
        assertNotNull(tc.getAnswerResults());
    }

    // Vérifie que le code JUnit et l'exercice parent sont strictement obligatoires.
    @Test
    void testConstructorRejectNulls() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

        assertThrows(NullPointerException.class, () -> new TestCase(null, 1, true, ex));
        assertThrows(NullPointerException.class, () -> new TestCase("Code", 1, true, null));
    }

    // Vérifie les setters pour la mise à jour du code et de la visibilité.
    @Test
    void testSetters() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
        TestCase tc = new TestCase("Old", 1, false, ex);

        tc.setJunitCode("New");
        tc.setVisible(true);

        assertEquals("New", tc.getJunitCode());
        assertTrue(tc.isVisible());

        assertThrows(NullPointerException.class, () -> tc.setJunitCode(null));
    }

    // Vérifie l'encapsulation (Copie Défensive) de la liste des résultats.
    @Test
    void testAnswerResultsDefensiveCopy() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise ex = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        TestCase tc = new TestCase("Junit", 1, true, ex);
        Answer answer = new Answer("C", "S", "F", u, ex);

        AnswerResult res = new AnswerResult(true, "M", "H", 0, tc, answer);

        List<AnswerResult> copy = tc.getAnswerResults();
        copy.add(res); // On modifie la copie

        assertNotNull(copy);
        assertNotSame(copy, tc.getAnswerResults());
    }
}