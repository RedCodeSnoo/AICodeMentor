package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ExerciseTest {

    // Vérifie que le constructeur initialise tous les champs correctement et que les listes sont vides mais non nulles.
    @Test
    void testCreateExerciseAndConcepts() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise(
                "Titre", "Desc", Difficulty.L1, Language.JAVA,
                "void f()", "return;", teacher
        );

        assertEquals("Titre", ex.getTitle());
        assertEquals("Desc", ex.getDescription());
        assertEquals(Difficulty.L1, ex.getDifficulty());
        assertEquals(Language.JAVA, ex.getLanguage());
        assertEquals("void f()", ex.getFunctionSignature());
        assertEquals("return;", ex.getSolutionCode());
        assertFalse(ex.isPublished());
        assertEquals(teacher, ex.getCreatedBy());
        assertNotNull(ex.getCreatedAt());
        assertTrue(ex.getConcepts().isEmpty());
        assertTrue(ex.getTestCases().isEmpty());
    }

    // Vérifie que le constructeur vide (JPA) initialise les collections pour éviter les erreurs.
    @Test
    void testNoArgConstructor() {
        Exercise ex = new Exercise();
        assertNotNull(ex.getConcepts());
        assertNotNull(ex.getTestCases());
        assertNotNull(ex.getAnswers());
    }

    // Vérifie que le constructeur refuse strictement tous les paramètres nulls.
    @Test
    void testConstructorRejectNulls() {
        User t = new User("p", "f", "l", Role.TEACHER);
        assertThrows(NullPointerException.class, () -> new Exercise(null, "D", Difficulty.L1, Language.JAVA, "S", "C", t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", null, Difficulty.L1, Language.JAVA, "S", "C", t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", null, Language.JAVA, "S", "C", t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, null, "S", "C", t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, null, "C", t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", null, t));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", null));
    }

    // Vérifie la méthode métier de mise à jour du contenu de l'exercice.
    @Test
    void testUpdateContent() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("Old", "Old", Difficulty.L1, Language.JAVA, "Old", "Old", teacher);

        ex.updateContent("New Title", "New Desc", Difficulty.M2, Language.PYTHON, "New Sig", "New Sol");

        assertEquals("New Title", ex.getTitle());
        assertEquals("New Desc", ex.getDescription());
        assertEquals(Difficulty.M2, ex.getDifficulty());
        assertEquals(Language.PYTHON, ex.getLanguage());
        assertEquals("New Sig", ex.getFunctionSignature());
        assertEquals("New Sol", ex.getSolutionCode());
    }

    // Vérifie que la mise à jour rejette les valeurs nulles.
    @Test
    void testUpdateContentRejectNulls() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

        assertThrows(NullPointerException.class, () -> ex.updateContent(null, "D", Difficulty.L1, Language.JAVA, "S", "C"));
        assertThrows(NullPointerException.class, () -> ex.updateContent("T", null, Difficulty.L1, Language.JAVA, "S", "C"));
    }

    // Vérifie le basculement de l'état publié/brouillon.
    @Test
    void testSetPublished() {
        Exercise ex = new Exercise();
        assertFalse(ex.isPublished());
        ex.setPublished(true);
        //noinspection ConstantValue
        assertTrue(ex.isPublished());
    }

    // Vérifie l'ajout de concepts, l'unicité (pas de doublons) et le nettoyage de la liste.
    @Test
    void testConceptsManagement() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

        Concept c1 = new Concept("Boucles");
        Concept c2 = new Concept("Tableaux");

        ex.addConcept(c1);
        ex.addConcept(c2);
        ex.addConcept(c1);

        assertEquals(2, ex.getConcepts().size());
        assertTrue(ex.getConcepts().contains(c1));
        assertTrue(ex.getConcepts().contains(c2));

        ex.clearConcepts();
        assertTrue(ex.getConcepts().isEmpty());
    }

    // Vérifie que l'ajout d'un concept null est impossible.
    @Test
    void testAddConceptRejectNull() {
        Exercise ex = new Exercise();
        assertThrows(NullPointerException.class, () -> ex.addConcept(null));
    }

    // Vérifie l'encapsulation stricte : les listes retournées sont immuables et lèvent une exception si on tente de les modifier.
    @Test
    void testCannotModifyConceptsDirectly() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

        List<Concept> protectedList = ex.getConcepts();
        Concept hackerConcept = new Concept("Hacker");

        //noinspection DataFlowIssue
        assertThrows(UnsupportedOperationException.class, () -> protectedList.add(hackerConcept));
    }
}