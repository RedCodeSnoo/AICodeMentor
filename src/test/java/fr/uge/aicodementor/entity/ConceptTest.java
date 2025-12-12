package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ConceptTest {

    // Vérifie l'initialisation correcte d'un concept avec son nom.
    @Test
    void testCreateValidConcept() {
        Concept concept = new Concept("Recursion");
        assertEquals("Recursion", concept.getName());
        assertNull(concept.getId());
        assertTrue(concept.getExercises().isEmpty());
    }

    // Vérifie que le constructeur vide (requis par JPA) initialise bien la liste pour éviter les erreurs.
    @Test
    void testNoArgConstructor() {
        Concept concept = new Concept();
        assertNull(concept.getName());
        assertNotNull(concept.getExercises());
    }

    // Vérifie que le nom du concept est obligatoire.
    @Test
    void testConstructorRejectNull() {
        assertThrows(NullPointerException.class, () -> new Concept(null));
    }

    // Vérifie la logique d'ajout interne : la relation est stockée et les doublons sont ignorés.
    @Test
    void testAddExerciseRelationAndDeduplication() {
        Concept concept = new Concept("Recursion");
        User prof = new User("p@u.fr", "P", "N", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.M1, Language.JAVA, "Sig", "Sol", prof);

        // Premier ajout
        concept.internalAddExercise(ex);

        // Tentative de doublon (doit être ignorée grace au !contains)
        concept.internalAddExercise(ex);

        assertEquals(1, concept.getExercises().size());
        assertEquals(ex, concept.getExercises().getFirst());
    }

    // Vérifie que l'ajout d'un exercice null est interdit.
    @Test
    void testInternalAddExerciseRejectNull() {
        Concept concept = new Concept("Test");
        assertThrows(NullPointerException.class, () -> concept.internalAddExercise(null));
    }

    // Vérifie l'encapsulation (Copie Défensive) : modifier la liste récupérée ne touche pas le concept.
    @Test
    void testGetExercisesDefensiveCopy() {
        Concept concept = new Concept("Test");
        User prof = new User("p", "P", "N", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "S", prof);

        concept.internalAddExercise(ex);

        List<Exercise> copy = concept.getExercises();
        copy.clear(); // On vide la copie

        assertFalse(concept.getExercises().isEmpty(), "La liste interne doit rester intacte");
    }
}