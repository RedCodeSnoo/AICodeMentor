package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TestCaseTest {

    // Teste la création d'un TestCase valide et vérifie l'initialisation des champs simples et des relations
    @Test
    void testCreateValidTestCase() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

        TestCase tc = new TestCase("@Test void t() {}", 1, true, ex);

        assertNull(tc.getId()); // ID null avant persistence
        assertEquals("@Test void t() {}", tc.getJunitCode());
        assertEquals(1, tc.getOrderIndex());
        assertTrue(tc.isVisible());
        assertEquals(ex, tc.getExercise());
        assertTrue(tc.getAnswerResults().isEmpty());
    }

    // Teste le constructeur par défaut requis par JPA pour s'assurer qu'il ne plante pas
    @Test
    void testDefaultConstructor() {
        TestCase tc = new TestCase();

        assertNull(tc.getId());
        assertNull(tc.getJunitCode());
        assertNull(tc.getExercise());
        assertNotNull(tc.getAnswerResults()); // La liste doit être initialisée
        assertTrue(tc.getAnswerResults().isEmpty());
    }

    // Teste que le constructeur rejette les paramètres nuls pour garantir la robustesse
    @Test
    void testConstructorRejectNulls() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);

        assertThrows(NullPointerException.class, () -> new TestCase(null, 1, true, ex));
        assertThrows(NullPointerException.class, () -> new TestCase("code", 1, true, null));
    }

    // Teste l'encapsulation de la liste des résultats (doit être immuable depuis l'extérieur)
    @Test
    void testAnswerResultsEncapsulation() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
        TestCase tc = new TestCase("code", 1, true, ex);

        List<AnswerResult> results = tc.getAnswerResults();
        AnswerResult fakeResult = new AnswerResult();

        // Lambda expression pour vérifier que l'ajout est interdit
        assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
    }

    // Teste la méthode package-private utilisée par AnswerResult pour la cohérence bidirectionnelle
    @Test
    void testInternalAddAnswerResult() {
        User prof = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Exo 1", "Desc", Difficulty.L1, Language.JAVA, "void f()", "{}", prof);
        TestCase tc = new TestCase("code", 1, true, ex);
        AnswerResult res = new AnswerResult();

        // On vérifie que la méthode ajoute bien l'élément à la liste interne
        tc.internalAddAnswerResult(res);

        assertEquals(1, tc.getAnswerResults().size());
        assertTrue(tc.getAnswerResults().contains(res));
    }

    // Teste que la méthode interne rejette les nulls
    @Test
    void testInternalAddRejectNull() {
        TestCase tc = new TestCase();
        assertThrows(NullPointerException.class, () -> tc.internalAddAnswerResult(null));
    }
}