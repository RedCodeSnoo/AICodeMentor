package fr.uge.aicodementor.service.llm.strategy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JavaScriptLanguageStrategyTest {

  private final JavaScriptLanguageStrategy strategy = new JavaScriptLanguageStrategy();

  @Test
  void testCleanResultRemovesAssertRequire() {
    var code = """
            const assert = require('assert');
            function solve() { return 1; }
            """;
    var cleaned = strategy.cleanResult(code, "SOLUTION");
    assertFalse(cleaned.contains("require('assert')"));
    assertTrue(cleaned.contains("function solve"));
  }

  @Test
  void testParseTests() {
    var raw = """
            function test1() { assert.deepStrictEqual(1,1); }
            function test2() { assert.deepStrictEqual(2,2); }
            """;
    var tests = strategy.parseTests(raw);

    assertEquals(2, tests.size());
    assertTrue(tests.getFirst().junitCode().contains("function test1"));
  }
}