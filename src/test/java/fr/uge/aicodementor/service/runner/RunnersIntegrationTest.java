package fr.uge.aicodementor.service.runner;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RunnersIntegrationTest {

  // ==========================================
  // TEST JAVA
  // ==========================================
  @Test
  @Tag("integration")
  void testJavaRunner_Success() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));
    assertSuccess(result);
  }

  @Test
  @Tag("integration")
  void testJavaRunner_Timeout() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
    assertTrue(result.feedback().contains("Temps écoulé"));
  }

  // ==========================================
  // TEST PYTHON
  // ==========================================
  @Test
  @Tag("integration")
  void testPythonRunner_Success() {
    var runner = new PythonRunner();
    var studentCode = """
            def add(a, b):
                return a + b
            """;
    var testCode = """
            def test_add():
                assert_eq(add(2, 3), 5)
            """;
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));

    assertSuccess(result);
  }

  @Test
  @Tag("integration")
  void testPythonRunner_SyntaxError() {
    var runner = new PythonRunner();
    var studentCode = """
            def add(a, b)
                return a + b
            """;
    var testCase = createTest("def test(): pass");
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertNotEquals("SUCCESS", result.globalStatus());
    assertTrue(result.feedback().contains("SyntaxError") || result.feedback().contains("invalid syntax"));
  }

  // ==========================================
  // TEST JAVASCRIPT
  // ==========================================
  @Test
  @Tag("integration")
  void testJsRunner_Success() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));
    assertSuccess(result);
  }

  @Test
  @Tag("integration")
  void testJsRunner_NoTests() {
    var runner = new JavaScriptRunner();
    var studentCode = "function f() {}";
    var result = runner.execute(studentCode, List.of());

    assertFalse(result.success());
    assertEquals("ERROR", result.globalStatus());
    assertTrue(result.feedback().contains("Aucun test"));
  }

  @Test
  @Tag("integration")
  void testJsRunner_SyntaxError() {
    var runner = new JavaScriptRunner();
    var studentCode = """
            function add(a, b) {
                return a + b
            """;
    var testCase = createTest("function test(){}");
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("RUNTIME_ERROR", result.globalStatus());
    assertNotNull(result.feedback());
    assertTrue(result.feedback().contains("Ligne") || result.feedback().contains("accolade"));
  }

  @Test
  @Tag("integration")
  void testJsRunner_Timeout() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
  }

  @Test
  @Tag("integration")
  void testJsRunner_EmptyTests() {
    var runner = new JavaScriptRunner();
    var result = runner.execute("code", List.of());
    assertFalse(result.success());
    assertEquals("ERROR", result.globalStatus());
    assertTrue(result.feedback().contains("Aucun test"));
  }

  // ==========================================
  // TEST C (GCC)
  // ==========================================
  @Test
  @Tag("integration")
  void testCRunner_Success() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));
    assertSuccess(result);
  }

  @Test
  @Tag("integration")
  void testCRunner_WrongLogic() {
    var runner = new CRunner();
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));
    assertFalse(result.success());
    assertEquals("FAILED", result.globalStatus());

    assertFalse(result.results().isEmpty());
    assertFalse(result.results().getFirst().passed());
  }

  @Test
  @Tag("integration")
  void testCRunner_CompilationError() {
    var runner = new CRunner();
    var studentCode = """
            int add(int a, int b) {
                return a + b
            """;
    var testCase = createTest("void test() {}");
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("COMPILATION_ERROR", result.globalStatus());
    assertNotNull(result.feedback());
    assertTrue(result.feedback().contains("Ligne") || result.feedback().contains("error"));
  }

  @Test
  @Tag("integration")
  void testCRunner_Timeout() {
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
    var testCase = createTest(testCode);
    var result = runner.execute(studentCode, List.of(testCase));

    assertFalse(result.success());
    assertEquals("TIMEOUT", result.globalStatus());
  }

  @Test
  @Tag("integration")
  void testCRunner_EmptyTests() {
    var runner = new CRunner();
    var result = runner.execute("int main(){}", List.of());

    assertFalse(result.success());
    assertEquals("ERROR", result.globalStatus());
    assertTrue(result.feedback().contains("Aucun test"));
  }

  // ==========================================
  // UTILITAIRES
  // ==========================================

  private TestCase createTest(String code) {
    var tc = new TestCase();
    try {
      setField(tc, "id", (Long) 1L);
      setField(tc, "junitCode", code);
      setField(tc, "visible", true);
    } catch (Exception e) {
      throw new RuntimeException("Erreur init TestCase", e);
    }
    return tc;
  }

  private void setField(Object target, String fieldName, Object value) throws ReflectiveOperationException {
    var field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  private void assertSuccess(SubmissionResultDTO result) {
    assertTrue(result.success());
    assertEquals("SUCCESS", result.globalStatus());
    assertFalse(result.results().isEmpty());
    assertTrue(result.results().getFirst().passed());
  }
}