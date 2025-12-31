package fr.uge.aicodementor.service.generation;

import fr.uge.aicodementor.enums.Language;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
class LocalLLMServiceTest {

  @Inject
  LocalLLMService llmService;

  // Vérifie que la demande de modification de titre est bien transmise au client LLM et retourne le résultat attendu.
  @Test
  void shouldModifyExerciseTitleCorrectly() {
    var context = new ExerciseContext("Desc", "Sig", "Code", List.of(), Language.JAVA);

    // Le FakeLlamaClient est configuré pour renvoyer "Titre Modifié" quand on lui demande un titre
    var result = llmService.modifyExercise("TITLE", "Instruction", "Old Title", context);

    assertEquals("Titre Modifié", result);
  }

  // Vérifie que la génération d'indice retourne bien la réponse simulée par le client LLM.
  @Test
  void shouldGenerateHintCorrectly() {
    var hint = llmService.generateHint("Desc", "Sol", "Code", "Fail", "Err");

    // Le FakeLlamaClient renvoie toujours cet indice spécifique pour les tests
    assertEquals("Indice: Regarde la boucle.", hint);
  }

  // Vérifie que le service assemble correctement les parties JSON, Solution et Tests pour créer un objet complet.
  @Test
  void shouldAssembleExerciseFromGeneratedParts() {
    var jsonPart = """
            {
                "title": "Titre Exo",
                "description": "Description Exo",
                "difficulty": "L1",
                "language": "JAVA",
                "functionSignature": "void f()",
                "concepts": []
            }
            """;
    var solutionPart = "class Solution {}";
    var testPart = "@Test void test1() {}";

    var result = llmService.assemble(jsonPart, solutionPart, testPart);

    assertEquals("Titre Exo", result.title());
    assertEquals("JAVA", result.language());

    assertEquals("public static void f()", result.functionSignature());

    // Le service doit avoir parsé les tests
    assertFalse(result.testCases().isEmpty());
  }

  // Vérifie que le streaming de la solution envoie bien des données au consommateur.
  @Test
  void shouldStreamSolutionContent() {
    var receivedContent = new StringBuilder();
    var previousJson = """
            {
                "title": "Exo",
                "description": "D",
                "difficulty": "L1",
                "language": "JAVA",
                "functionSignature": "void f()",
                "concepts": []
            }
            """;

    llmService.stream(GenerationStep.SOLUTION, previousJson, Language.JAVA, receivedContent::append);

    assertFalse(receivedContent.isEmpty());
    // Le FakeLlamaClient renvoie généralement un squelette de code contenant "void"
    assertTrue(receivedContent.toString().contains("void"));
  }

  // Vérifie que le streaming du squelette (première étape) génère bien le JSON attendu.
  @Test
  void shouldStreamSkeletonJson() {
    var receivedContent = new StringBuilder();

    llmService.stream(GenerationStep.SKELETON, "Sujet de l'exo", Language.JAVA, receivedContent::append);

    var output = receivedContent.toString();
    // Le FakeLlamaClient renvoie un JSON simulé contenant "Exo Test" comme titre
    assertTrue(output.contains("Exo Test"), "Le flux doit contenir le JSON simulé par le FakeLLM");
  }

  // Vérifie que le streaming des tests fonctionne et utilise la signature extraite du JSON précédent.
  @Test
  void shouldStreamTestCode() {
    var receivedContent = new StringBuilder();
    var jsonInput = """
            {
                "title": "T",
                "description": "D",
                "difficulty": "L1",
                "language": "JAVA",
                "functionSignature": "void maMethode()",
                "concepts": []
            }
            """;

    llmService.stream(GenerationStep.TESTS, jsonInput, Language.JAVA, receivedContent::append);

    assertFalse(receivedContent.isEmpty());
    assertTrue(receivedContent.toString().contains("void"), "Le flux doit contenir du code Java");
  }
}