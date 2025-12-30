package fr.uge.aicodementor.service.llm.strategy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaLanguageStrategyTest {

  private final JavaLanguageStrategy strategy = new JavaLanguageStrategy();

  @Test
  void testGetTestPromptEnforcesJunit5() {
    var prompt = strategy.getTestPrompt("myMethod", 2);
    assertTrue(prompt.contains("junit.jupiter"));
  }

  @Test
  void testParseTestsSplitsCorrectly() {
    var generatedTests = """
            @Test
            void testOne() { assertEquals(1, 1); }
            @Test
            void testTwo() { assertEquals(2, 2); }
            """;

    var results = strategy.parseTests(generatedTests);

    assertEquals(2, results.size());
    assertTrue(results.getFirst().junitCode().contains("@Test"));
    assertTrue(results.getFirst().junitCode().contains("testOne"));
  }
}