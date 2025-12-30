package fr.uge.aicodementor.service.llm.strategy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PythonLanguageStrategyTest {

  private final PythonLanguageStrategy strategy = new PythonLanguageStrategy();

  @Test
  void testCleanResultRemovesMainGuard() {
    var code = """
            def solve(x): return x
            if __name__ == "__main__":
                print(solve(2))
            """;
    var cleaned = strategy.cleanResult(code, "SOLUTION");

    assertTrue(cleaned.contains("def solve(x):"));
    assertFalse(cleaned.contains("if __name__"));
  }

  @Test
  void testParseTestsSplitsFunctions() {
    var code = """
            def test_one(): assert_eq(1, 1)
            def test_two(): assert_eq(2, 2)
            """;
    var tests = strategy.parseTests(code);

    assertEquals(2, tests.size());
    assertTrue(tests.getFirst().junitCode().startsWith("def test_one"));
  }
}