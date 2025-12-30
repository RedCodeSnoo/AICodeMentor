package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExerciseTest {

  // Teste la création d'un exercice valide avec tous ses paramètres obligatoires
  @Test
  void testCreateValidExercise() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var titre = "Titre";
    var description = "Description";
    var signature = "Signature";
    var solution = "Solution";
    var ex = new Exercise(
            titre, description, Difficulty.L1, Language.JAVA,
            signature, solution, teacher);

    assertNull(ex.getId()); // ID null avant persistence
    assertEquals(titre, ex.getTitle());
    assertEquals(description, ex.getDescription());
    assertEquals(Difficulty.L1, ex.getDifficulty());
    assertEquals(Language.JAVA, ex.getLanguage());
    assertEquals(signature, ex.getFunctionSignature());
    assertEquals(solution, ex.getSolutionCode());
    assertEquals(teacher, ex.getCreatedBy());
    assertNotNull(ex.getCreatedAt());
    assertFalse(ex.isPublished());
    assertTrue(ex.getConcepts().isEmpty());
    assertTrue(ex.getTestCases().isEmpty());
    assertTrue(ex.getAnswers().isEmpty());
  }

  // Teste le constructeur par défaut requis par JPA pour l'hydratation
  @Test
  void testDefaultConstructor() {
    var ex = new Exercise();

    assertNotNull(ex.getCreatedAt());
    assertNotNull(ex.getConcepts());
    assertNotNull(ex.getTestCases());
    assertNotNull(ex.getAnswers());
    assertTrue(ex.getConcepts().isEmpty());
  }

  // Teste que le constructeur rejette tous les paramètres nuls (Fail-fast)
  @Test
  void testConstructorRejectNulls() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);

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
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("Old", "Old", Difficulty.L1, Language.JAVA, "Old", "Old", teacher);

    var newTitle = "New Title";
    var newDescription = "New Description";
    var newSignature = "New Signature";
    var newSolution = "New Solution";
    ex.updateContent(newTitle, newDescription, Difficulty.M2, Language.PYTHON, newSignature, newSolution);

    assertEquals(newTitle, ex.getTitle());
    assertEquals(newDescription, ex.getDescription());
    assertEquals(Difficulty.M2, ex.getDifficulty());
    assertEquals(Language.PYTHON, ex.getLanguage());
    assertEquals(newSignature, ex.getFunctionSignature());
    assertEquals(newSolution, ex.getSolutionCode());
  }

  // Teste que la méthode updateContent rejette les valeurs nulles
  @Test
  void testUpdateContentRejectNulls() {
    var ex = new Exercise();
    assertThrows(NullPointerException.class, () -> ex.updateContent(null, "D", Difficulty.L1, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> ex.updateContent("T", null, Difficulty.L1, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> ex.updateContent("T", "D", null, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> ex.updateContent("T", "D", Difficulty.L1, null, "S", "C"));
    assertThrows(NullPointerException.class, () -> ex.updateContent("T", "D", Difficulty.L1, Language.JAVA, null, "C"));
    assertThrows(NullPointerException.class, () -> ex.updateContent("T", "D", Difficulty.L1, Language.JAVA, "S", null));
  }

  // Teste le changement d'état de publication
  @Test
  void testSetPublished() {
    var ex = new Exercise();
    assertFalse(ex.isPublished());

    ex.setPublished(true);
    assertTrue(ex.isPublished());

    ex.setPublished(false);
    assertFalse(ex.isPublished());
  }

  // Teste l'ajout, la duplication et le nettoyage des concepts
  @Test
  void testConceptsManagement() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
    var c1 = new Concept("Boucles");
    var c2 = new Concept("Tableaux");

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
    assertTrue(ex.getConcepts().contains(c1));
    assertTrue(ex.getConcepts().contains(c2));

    // Nettoyage
    ex.clearConcepts();
    assertTrue(ex.getConcepts().isEmpty());
  }

  // Teste que l'ajout de concept rejette null
  @Test
  void testAddConceptRejectNull() {
    var ex = new Exercise();
    assertThrows(NullPointerException.class, () -> ex.addConcept(null));
  }

  // Teste le nettoyage de la liste des tests
  @Test
  void testClearTestCases() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

    ex.clearTestCases();
    assertTrue(ex.getTestCases().isEmpty());
  }

  // Teste l'encapsulation de la liste des concepts (doit être immuable)
  @Test
  void testConceptsEncapsulation() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var ex = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
    var c1 = new Concept("C1");
    var concepts = ex.getConcepts();

    assertThrows(UnsupportedOperationException.class, () -> concepts.add(c1));
  }

  // Teste l'encapsulation de la liste des TestCases (doit être immuable)
  @Test
  void testTestCasesEncapsulation() {
    var ex = new Exercise();
    var tests = ex.getTestCases();
    var tc = new TestCase();

    assertThrows(UnsupportedOperationException.class, () -> tests.add(tc));
  }

  // Teste l'encapsulation de la liste des réponses (doit être immuable)
  @Test
  void testAnswersEncapsulation() {
    var ex = new Exercise();
    var answers = ex.getAnswers();
    var answer = new Answer();

    assertThrows(UnsupportedOperationException.class, () -> answers.add(answer));
  }
}