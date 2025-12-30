package fr.uge.aicodementor.service.llm.strategy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CLanguageStrategyTest {

  private final CLanguageStrategy strategy = new CLanguageStrategy();

  @Test
  void testGetSolutionPromptEnforcesStructs() {
    var prompt = strategy.getSolutionPrompt();
    assertTrue(prompt.contains("typedef struct"));
    assertTrue(prompt.contains("Standard C11"));
  }

  @Test
  void testCleanResultRemovesMainAndIncludes() {
    var dirtyCode = """
            #include <stdio.h>
            typedef struct { int x; } Point;
            void solve() {}
            int main() { return 0; }
            """;
    var cleaned = strategy.cleanResult(dirtyCode, "SOLUTION");

    assertFalse(cleaned.contains("#include"));
    assertFalse(cleaned.contains("int main"));
    assertTrue(cleaned.contains("typedef struct"));
  }

  @Test
  void testParseTests() {
    var rawTests = """
            void test_basic() { assert_eq(1, 1); }
            void test_complex() { assert_eq(2, 2); }
            """;
    var tests = strategy.parseTests(rawTests);

    assertEquals(2, tests.size());
    assertTrue(tests.getFirst().junitCode().contains("test_basic"));
  }
}