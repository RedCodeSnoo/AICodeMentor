package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AnswerTest {

    // Teste la création d'une réponse valide et vérifie l'initialisation des champs
    @Test
    void testCreateValidAnswer() {
        User student = new User("s@uge.fr", "S", "N", Role.STUDENT);
        User prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
        Exercise ex = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

        Answer answer = new Answer("return 0;", "PENDING", "Waiting", student, ex);

        assertNull(answer.getId());
        assertEquals("return 0;", answer.getCode());
        assertEquals("PENDING", answer.getStatus());
        assertEquals("Waiting", answer.getFeedback());
        assertEquals(student, answer.getAnsweredBy());
        assertEquals(ex, answer.getExercise());
        assertNotNull(answer.getAnsweredAt());
        assertTrue(answer.getResults().isEmpty());
    }

    // Teste le constructeur par défaut (requis par JPA)
    @Test
    void testDefaultConstructor() {
        Answer answer = new Answer();

        assertNull(answer.getId());
        assertNotNull(answer.getAnsweredAt());
        assertNotNull(answer.getResults());
        assertTrue(answer.getResults().isEmpty());
    }

    // Teste que le constructeur rejette les paramètres nuls
    @Test
    void testConstructorRejectNulls() {
        User student = new User("s@uge.fr", "S", "N", Role.STUDENT);
        User prof = new User("p@uge.fr", "P", "N", Role.TEACHER);
        Exercise ex = new Exercise("Ex", "D", Difficulty.L1, Language.JAVA, "S", "Sol", prof);

        assertThrows(NullPointerException.class, () -> new Answer(null, "S", "F", student, ex));
        assertThrows(NullPointerException.class, () -> new Answer("C", null, "F", student, ex));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", null, student, ex));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", null, ex));
        assertThrows(NullPointerException.class, () -> new Answer("C", "S", "F", student, null));
    }

    // Teste l'encapsulation de la liste des résultats (doit être immuable)
    @Test
    void testResultsEncapsulation() {
        Answer answer = new Answer();
        List<AnswerResult> results = answer.getResults();
        AnswerResult fakeResult = new AnswerResult();

        // Vérifie qu'on ne peut pas modifier la liste de l'extérieur
        assertThrows(UnsupportedOperationException.class, () -> results.add(fakeResult));
    }

    // Teste la méthode interne utilisée pour la cohérence bidirectionnelle
    @Test
    void testInternalAddResult() {
        User u = new User("u", "f", "l", Role.STUDENT);
        User p = new User("p", "f", "l", Role.TEACHER);
        Exercise e = new Exercise("t", "d", Difficulty.L1, Language.JAVA, "s", "c", p);
        Answer answer = new Answer("code", "OK", "F", u, e);

        // On simule l'ajout via la méthode interne (normalement fait par AnswerResult)
        AnswerResult result = new AnswerResult();

        answer.internalAddResult(result);

        assertEquals(1, answer.getResults().size());
        assertTrue(answer.getResults().contains(result));
    }

    // Teste que la méthode interne rejette null
    @Test
    void testInternalAddResultRejectNull() {
        Answer answer = new Answer();
        assertThrows(NullPointerException.class, () -> answer.internalAddResult(null));
    }
}