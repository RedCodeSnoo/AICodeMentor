package fr.uge.aicodementor.service.runner;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RunnersIntegrationTest {

  // ==========================================
  // TESTS JAVA
  // ==========================================

  // Vérifie qu'un code Java valide passe les tests avec succès.
  @Test
  @Tag("integration")
  void shouldExecuteJavaCodeSuccessfully() {
    var runner = new JavaRunner();
    var studentCode = """
                public static int add(int a, int b) {
                    return a + b;
                }
            """;
    var testCode = """
                @org.junit.jupiter.api.Test
                void testAdd() {
                    org.junit.jupiter.api.Assertions.assertEquals(5, ExerciseRunner.add(2, 3));
                }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertExecutionSuccess(result);
  }

  // Vérifie que le runner Java détecte et interrompt les boucles infinies.
  @Test
  @Tag("integration")
  void shouldDetectTimeoutInJavaCode() {
    var runner = new JavaRunner();
    var studentCode = """
                public static int add(int a, int b) {
                    while(true) {}
                }
            """;
    var testCode = """
                @org.junit.jupiter.api.Test
                void testAdd() {
                    ExerciseRunner.add(1, 2);
                }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
    assertTrue(result.feedback().contains("Temps écoulé"));
  }

  // ==========================================
  // TESTS PYTHON
  // ==========================================

  // Vérifie qu'un code Python correct est exécuté avec succès.
  @Test
  @Tag("integration")
  void shouldExecutePythonCodeSuccessfully() {
    var runner = new PythonRunner();
    var studentCode = """
            def add(a, b):
                return a + b
            """;
    var testCode = """
            def test_add():
                assert_eq(add(2, 3), 5)
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertExecutionSuccess(result);
  }

  // Vérifie que les erreurs de syntaxe Python sont correctement remontées.
  @Test
  @Tag("integration")
  void shouldDetectSyntaxErrorInPythonCode() {
    var runner = new PythonRunner();
    var studentCode = """
            def add(a, b)
                return a + b
            """;
    var testCase = createTestCase("def test(): pass");

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertNotEquals("SUCCESS", result.globalStatus());
    assertTrue(result.feedback().contains("SyntaxError") || result.feedback().contains("invalid syntax"));
  }

  // ==========================================
  // TESTS JAVASCRIPT
  // ==========================================

  // Vérifie qu'un code JavaScript valide est exécuté correctement.
  @Test
  @Tag("integration")
  void shouldExecuteJavaScriptCodeSuccessfully() {
    var runner = new JavaScriptRunner();
    var studentCode = """
            function add(a, b) {
                return a + b;
            }
            """;
    var testCode = """
            function test_add() {
                const res = add(2, 3);
                if (res !== 5) throw new Error("Attendu 5, reçu " + res);
            }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertExecutionSuccess(result);
  }

  // Vérifie que le runner JS échoue proprement si aucun test n'est fourni.
  @Test
  @Tag("integration")
  void shouldFailWhenNoTestsProvidedForJavaScript() {
    var runner = new JavaScriptRunner();
    var studentCode = "function f() {}";

    var result = runner.execute(studentCode, List.of());

    assertFalse(result.success());
    assertEquals("ERROR", result.globalStatus());
    assertTrue(result.feedback().contains("Aucun test"));
  }

  // Vérifie que les erreurs de syntaxe JavaScript sont détectées.
  @Test
  @Tag("integration")
  void shouldDetectSyntaxErrorInJavaScriptCode() {
    var runner = new JavaScriptRunner();
    var studentCode = """
            function add(a, b) {
                return a + b
            """;
    var testCase = createTestCase("function test(){}");

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("RUNTIME_ERROR", result.globalStatus());
    assertNotNull(result.feedback());
    // On vérifie des mots clés typiques d'erreur de parsing JS
    assertTrue(result.feedback().contains("Ligne") || result.feedback().contains("accolade") || result.feedback().contains("SyntaxError"));
  }

  // Vérifie que le runner JS gère les timeouts (boucles infinies).
  @Test
  @Tag("integration")
  void shouldDetectTimeoutInJavaScriptCode() {
    var runner = new JavaScriptRunner();
    var studentCode = """
            function add(a, b) {
                while(true) {}
                return a + b;
            }
            """;
    var testCode = """
            function test_inf() {
                add(1, 2);
            }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
  }

  // ==========================================
  // TESTS C (GCC)
  // ==========================================

  // Vérifie qu'un programme C valide compile et s'exécute correctement.
  @Test
  @Tag("integration")
  void shouldExecuteCCodeSuccessfully() {
    var runner = new CRunner();
    var studentCode = """
            int add(int a, int b) {
                return a + b;
            }
            """;
    var testCode = """
            void test_add() {
                assert_eq(add(2, 3), 5);
            }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertExecutionSuccess(result);
  }

  // Vérifie que le runner C détecte les erreurs de logique (tests échoués).
  @Test
  @Tag("integration")
  void shouldDetectLogicErrorInCCode() {
    var runner = new CRunner();
    // Code incorrect : soustraction au lieu d'addition
    var studentCode = """
            int add(int a, int b) {
                return a - b;
            }
            """;
    var testCode = """
            void test_add() {
                assert_eq(add(2, 3), 5);
            }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("FAILED", result.globalStatus());
    assertFalse(result.results().isEmpty());
    assertFalse(result.results().getFirst().passed());
  }

  // Vérifie que les erreurs de compilation C sont remontées.
  @Test
  @Tag("integration")
  void shouldDetectCompilationErrorInCCode() {
    var runner = new CRunner();
    var studentCode = """
            int add(int a, int b) {
                return a + b
            """; // Manque point-virgule et accolade
    var testCase = createTestCase("void test() {}");

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("COMPILATION_ERROR", result.globalStatus());
    assertNotNull(result.feedback());
    assertTrue(result.feedback().contains("Ligne") || result.feedback().contains("error"));
  }

  // Vérifie que le runner C gère les timeouts.
  @Test
  @Tag("integration")
  void shouldDetectTimeoutInCCode() {
    var runner = new CRunner();
    var studentCode = """
            int add(int a, int b) {
                while(1);
                return a + b;
            }
            """;
    var testCode = """
            void test_loop() {
                add(1, 2);
            }
            """;
    var testCase = createTestCase(testCode);

    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
  }

  // Vérifie que le runner C refuse l'exécution sans tests.
  @Test
  @Tag("integration")
  void shouldFailWhenNoTestsProvidedForC() {
    var runner = new CRunner();
    var result = runner.execute("int main(){}", List.of());

    assertFalse(result.success());
    assertEquals("ERROR", result.globalStatus());
    assertTrue(result.feedback().contains("Aucun test"));
  }

  // ==========================================
  // UTILITAIRES
  // ==========================================

  // Crée une instance de TestCase en utilisant la réflexion pour définir les champs privés.
  private TestCase createTestCase(String junitCode) {
    var testCase = new TestCase();
    try {
      setField(testCase, "id", 1L);
      setField(testCase, "junitCode", junitCode);
      setField(testCase, "visible", true);
    } catch (Exception e) {
      throw new RuntimeException("Erreur lors de l'initialisation du TestCase pour les tests", e);
    }
    return testCase;
  }

  // Méthode générique pour définir un champ privé via réflexion.
  private void setField(Object target, String fieldName, Object value) throws ReflectiveOperationException {
    var field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  // Assertion commune pour vérifier un succès complet.
  private void assertExecutionSuccess(SubmissionResultDTO result) {
    assertTrue(result.success(), "L'exécution devrait être un succès");
    assertEquals("SUCCESS", result.globalStatus(), "Le statut global devrait être SUCCESS");
    assertFalse(result.results().isEmpty(), "Il devrait y avoir des résultats de tests");
    assertTrue(result.results().getFirst().passed(), "Le premier test devrait passer");
  }
}