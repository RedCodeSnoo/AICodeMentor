package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ExerciseTest {

    // Teste la création d'un exercice valide avec tous ses paramètres obligatoires
    @Test
    void testCreateValidExercise() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise(
                "Titre", "Desc", Difficulty.L1, Language.JAVA,
                "void f()", "return;", teacher
        );

        assertNull(ex.getId()); // ID null avant persistence
        assertEquals("Titre", ex.getTitle());
        assertEquals("Desc", ex.getDescription());
        assertEquals(Difficulty.L1, ex.getDifficulty());
        assertEquals(Language.JAVA, ex.getLanguage());
        assertEquals("void f()", ex.getFunctionSignature());
        assertEquals("return;", ex.getSolutionCode());
        assertEquals(teacher, ex.getCreatedBy());
        assertNotNull(ex.getCreatedAt());
        assertFalse(ex.isPublished());
        assertTrue(ex.getConcepts().isEmpty());
        assertTrue(ex.getTestCases().isEmpty());
        assertTrue(ex.getAnswers().isEmpty()); // Vérification ajoutée
    }

    // Teste le constructeur par défaut requis par JPA pour l'hydratation
    @Test
    void testDefaultConstructor() {
        Exercise ex = new Exercise();

        assertNotNull(ex.getCreatedAt());
        assertNotNull(ex.getConcepts());
        assertNotNull(ex.getTestCases());
        assertNotNull(ex.getAnswers()); // Vérification ajoutée
        assertTrue(ex.getConcepts().isEmpty());
    }

    // Teste que le constructeur rejette tous les paramètres nuls (Fail-fast)
    @Test
    void testConstructorRejectNulls() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);

        assertThrows(NullPointerException.class, () -> new Exercise(null, "D", Difficulty.L1, Language.JAVA, "S", "C", teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", null, Difficulty.L1, Language.JAVA, "S", "C", teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", null, Language.JAVA, "S", "C", teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, null, "S", "C", teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, null, "C", teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", null, teacher));
        assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", null));
    }

    // Teste la mise à jour du contenu de l'exercice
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

    // Teste que la méthode updateContent rejette les valeurs nulles
    @Test
    void testUpdateContentRejectNulls() {
        Exercise ex = new Exercise();
        assertThrows(NullPointerException.class, () -> ex.updateContent(null, "D", Difficulty.L1, Language.JAVA, "S", "C"));
    }

    // Teste le changement d'état de publication
    @Test
    void testSetPublished() {
        Exercise ex = new Exercise();
        assertFalse(ex.isPublished());

        ex.setPublished(true);
        assertTrue(ex.isPublished());

        ex.setPublished(false);
        assertFalse(ex.isPublished());
    }

    // Teste l'ajout, la duplication et le nettoyage des concepts
    @Test
    void testConceptsManagement() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
        Concept c1 = new Concept("Boucles");
        Concept c2 = new Concept("Tableaux");

        // Ajout normal
        ex.addConcept(c1);
        assertEquals(1, ex.getConcepts().size());
        assertTrue(ex.getConcepts().contains(c1));

        // Ajout d'un doublon (ne doit rien faire)
        ex.addConcept(c1);
        assertEquals(1, ex.getConcepts().size());

        // Ajout d'un second concept
        ex.addConcept(c2);
        assertEquals(2, ex.getConcepts().size());

        // Nettoyage
        ex.clearConcepts();
        assertTrue(ex.getConcepts().isEmpty());
    }

    // Teste que l'ajout de concept rejette null
    @Test
    void testAddConceptRejectNull() {
        Exercise ex = new Exercise();
        assertThrows(NullPointerException.class, () -> ex.addConcept(null));
    }

    // Teste le nettoyage de la liste des tests
    @Test
    void testClearTestCases() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

        ex.clearTestCases();
        assertTrue(ex.getTestCases().isEmpty());
    }

    // Teste l'encapsulation de la liste des concepts (doit être immuable)
    @Test
    void testConceptsEncapsulation() {
        User teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
        Exercise ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
        Concept c1 = new Concept("C1");
        List<Concept> concepts = ex.getConcepts();

        assertThrows(UnsupportedOperationException.class, () -> concepts.add(c1));
    }

    // Teste l'encapsulation de la liste des TestCases (doit être immuable)
    @Test
    void testTestCasesEncapsulation() {
        Exercise ex = new Exercise();
        List<TestCase> tests = ex.getTestCases();
        TestCase tc = new TestCase();

        assertThrows(UnsupportedOperationException.class, () -> tests.add(tc));
    }

    // Teste l'encapsulation de la liste des réponses (doit être immuable)
    @Test
    void testAnswersEncapsulation() {
        Exercise ex = new Exercise();
        List<Answer> answers = ex.getAnswers();
        Answer answer = new Answer();

        assertThrows(UnsupportedOperationException.class, () -> answers.add(answer));
    }
}