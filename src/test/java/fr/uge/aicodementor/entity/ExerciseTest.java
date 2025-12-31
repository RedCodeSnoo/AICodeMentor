package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExerciseTest {

  // Vérifie la création d'un exercice valide avec tous ses paramètres obligatoires.
  @Test
  void shouldCreateValidExerciseWithCorrectFields() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var title = "Titre";
    var description = "Description";
    var signature = "Signature";
    var solution = "Solution";
    var exercise = new Exercise(
      title, description, Difficulty.L1, Language.JAVA,
      signature, solution, teacher);

    assertNull(exercise.getId());
    assertEquals(title, exercise.getTitle());
    assertEquals(description, exercise.getDescription());
    assertEquals(Difficulty.L1, exercise.getDifficulty());
    assertEquals(Language.JAVA, exercise.getLanguage());
    assertEquals(signature, exercise.getFunctionSignature());
    assertEquals(solution, exercise.getSolutionCode());
    assertEquals(teacher, exercise.getCreatedBy());
    assertNotNull(exercise.getCreatedAt());
    assertFalse(exercise.isPublished());
    assertTrue(exercise.getConcepts().isEmpty());
    assertTrue(exercise.getTestCases().isEmpty());
    assertTrue(exercise.getAnswers().isEmpty());
  }

  // Vérifie que le constructeur par défaut initialise correctement les collections.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var exercise = new Exercise();

    assertNotNull(exercise.getCreatedAt());
    assertNotNull(exercise.getConcepts());
    assertNotNull(exercise.getTestCases());
    assertNotNull(exercise.getAnswers());
    assertTrue(exercise.getConcepts().isEmpty());
  }

  // Vérifie que le constructeur rejette tous les paramètres nuls.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingExerciseWithNulls() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);

    assertThrows(NullPointerException.class, () -> new Exercise(null, "D", Difficulty.L1, Language.JAVA, "S", "C", teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", null, Difficulty.L1, Language.JAVA, "S", "C", teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", "D", null, Language.JAVA, "S", "C", teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, null, "S", "C", teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, null, "C", teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", null, teacher));
    assertThrows(NullPointerException.class, () -> new Exercise("T", "D", Difficulty.L1, Language.JAVA, "S", "C", null));
  }

  // Vérifie la mise à jour complète du contenu de l'exercice.
  @Test
  void shouldUpdateExerciseContentCorrectly() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("Old", "Old", Difficulty.L1, Language.JAVA, "Old", "Old", teacher);

    var newTitle = "New Title";
    var newDescription = "New Description";
    var newSignature = "New Signature";
    var newSolution = "New Solution";
    exercise.updateContent(newTitle, newDescription, Difficulty.M2, Language.PYTHON, newSignature, newSolution);

    assertEquals(newTitle, exercise.getTitle());
    assertEquals(newDescription, exercise.getDescription());
    assertEquals(Difficulty.M2, exercise.getDifficulty());
    assertEquals(Language.PYTHON, exercise.getLanguage());
    assertEquals(newSignature, exercise.getFunctionSignature());
    assertEquals(newSolution, exercise.getSolutionCode());
  }

  // Vérifie que la méthode de mise à jour rejette les valeurs nulles.
  @Test
  void shouldThrowNullPointerExceptionWhenUpdatingContentWithNulls() {
    var exercise = new Exercise();
    assertThrows(NullPointerException.class, () -> exercise.updateContent(null, "D", Difficulty.L1, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> exercise.updateContent("T", null, Difficulty.L1, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> exercise.updateContent("T", "D", null, Language.JAVA, "S", "C"));
    assertThrows(NullPointerException.class, () -> exercise.updateContent("T", "D", Difficulty.L1, null, "S", "C"));
    assertThrows(NullPointerException.class, () -> exercise.updateContent("T", "D", Difficulty.L1, Language.JAVA, null, "C"));
    assertThrows(NullPointerException.class, () -> exercise.updateContent("T", "D", Difficulty.L1, Language.JAVA, "S", null));
  }

  // Vérifie le changement d'état de publication de l'exercice.
  @Test
  void shouldTogglePublishedState() {
    var exercise = new Exercise();
    assertFalse(exercise.isPublished());

    exercise.setPublished(true);
    assertTrue(exercise.isPublished());

    exercise.setPublished(false);
    assertFalse(exercise.isPublished());
  }

  // Vérifie l'ajout, la gestion des doublons et le nettoyage des concepts.
  @Test
  void shouldManageConceptsCorrectly() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
    var concept1 = new Concept("Boucles");
    var concept2 = new Concept("Tableaux");

    exercise.addConcept(concept1);
    assertEquals(1, exercise.getConcepts().size());
    assertTrue(exercise.getConcepts().contains(concept1));

    // Doublon ignoré
    exercise.addConcept(concept1);
    assertEquals(1, exercise.getConcepts().size());

    exercise.addConcept(concept2);
    assertEquals(2, exercise.getConcepts().size());

    exercise.clearConcepts();
    assertTrue(exercise.getConcepts().isEmpty());
  }

  // Vérifie que l'ajout d'un concept null est interdit.
  @Test
  void shouldThrowNullPointerExceptionWhenAddingNullConcept() {
    var exercise = new Exercise();
    assertThrows(NullPointerException.class, () -> exercise.addConcept(null));
  }

  // Vérifie le nettoyage complet de la liste des cas de test.
  @Test
  void shouldClearTestCasesList() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);

    exercise.clearTestCases();
    assertTrue(exercise.getTestCases().isEmpty());
  }

  // Vérifie l'encapsulation de la liste des concepts (immuable).
  @Test
  void shouldPreventModificationOfConceptsList() {
    var teacher = new User("prof@uge.fr", "Prof", "X", Role.TEACHER);
    var exercise = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "S", "C", teacher);
    var concept = new Concept("C1");
    var concepts = exercise.getConcepts();

    assertThrows(UnsupportedOperationException.class, () -> concepts.add(concept));
  }

  // Vérifie l'encapsulation de la liste des TestCases (immuable).
  @Test
  void shouldPreventModificationOfTestCasesList() {
    var exercise = new Exercise();
    var tests = exercise.getTestCases();
    var testCase = new TestCase();

    assertThrows(UnsupportedOperationException.class, () -> tests.add(testCase));
  }

  // Vérifie l'encapsulation de la liste des réponses (immuable).
  @Test
  void shouldPreventModificationOfAnswersList() {
    var exercise = new Exercise();
    var answers = exercise.getAnswers();
    var answer = new Answer();

    assertThrows(UnsupportedOperationException.class, () -> answers.add(answer));
  }
}