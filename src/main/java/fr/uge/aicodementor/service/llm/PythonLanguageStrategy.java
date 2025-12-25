package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class PythonLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final String PY_CONTEXT = """
    CONTEXT - EXECUTION ENVIRONMENT:
    Python 3.10+.
    Standard libraries are available.
    
    MANDATORY RULES:
    1. SYNTAX: Pythonic code (snake_case).
    2. TESTS: Write standalone test functions named 'test_...'. 
       - DO NOT use a 'class'.
       - USE 'assert_eq(actual, expected)' for assertions.
    """;

  @Override
  public String getSolutionPrompt() {
    return PY_CONTEXT + """
      \nTask: Write Python solution.
      CRITICAL:
      1. If the signature defines a helper class (e.g. 'class Node:'), YOU MUST INCLUDE IT FIRST.
      2. Then write the solution function.
      3. OUTPUT FULL CODE (Helper + Function). NO TESTS.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return PY_CONTEXT + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d standalone test functions.
      
      CRITICAL RULES:
      1. THE CODE IS ALREADY IMPORTED. DO NOT REDEFINE CLASSES OR FUNCTIONS.
      2. ANALYZE THE CODE STRUCTURE FIRST:
         - IF CLASS (OOP): You MUST instantiate it first.
           Example:
           def test_1():
               obj = MyClass()
               obj.method()
               assert_eq(obj.val, 1)
         - IF GLOBAL FUNCTION: Call it directly.
      3. API STRICTNESS:
         - NO '.size()' method on lists/strings -> Use 'len(x)'.
         - NO '.push()' on lists -> Use '.append()'.
         - CHECK return types. If void, do not assert the result.
      4. Format:
      def test_1():
          # Setup
          # Action
          assert_eq(actual, expected)
      OUTPUT ONLY THE FUNCTIONS. NO OTHER CODE.
      """.formatted(count);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: Python Architect. Task: Modify signature. If helper class needed, DEFINE IT. Output: Class + Def.",
        "Current: %s\nCode: %s\nGoal: %s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n# ---\n", ctx.existingTests());
        var usr = """
          Signature (includes Helpers):
          %s
          
          Existing Tests:
          %s
          
          Current Code:
          %s
          
          Instruction:
          %s
          """.formatted(ctx.signature(), tests, content, inst);
        yield new ModificationPrompt(PY_CONTEXT + "\nTask: Update code. OUTPUT FULL CODE (Helpers + Function). NO TESTS.", usr);
      }

      case "TEST" -> new ModificationPrompt(
        PY_CONTEXT + "\nRole: QA Engineer. Task: Modify test. Rules: def test_...():, no self, use assert_eq.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = PY_CONTEXT + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new Python test function.
          Format: def test_new(): assert_eq(..., ...)
          """.formatted(name);
        var usr = "Reference Solution:\n%s\n\nExisting Tests:\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n#---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type non géré en Python : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    String cleaned = code.replaceAll("```(?:python|py)?", "").replace("```", "").strip();

    if ("SOLUTION".equals(type)) {
      if (cleaned.contains("if __name__")) {
        cleaned = cleaned.substring(0, cleaned.indexOf("if __name__"));
      }
      if (cleaned.contains("def test_")) {
        cleaned = cleaned.substring(0, cleaned.indexOf("def test_"));
      }
    }
    return cleaned.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var tests = new ArrayList<TestCaseDTO>();
    var parts = rawCode.split("def\\s+test_");
    for (int i = 1; i < parts.length; i++) {
      String body = "def test_" + parts[i].stripTrailing();
      tests.add(new TestCaseDTO(body, true));
    }
    if (tests.isEmpty() && !rawCode.isBlank()) {
      tests.add(new TestCaseDTO(rawCode.trim(), true));
    }
    return tests;
  }

  private String formatTestUserPrompt(String target, String sol, List<String> others, String inst) {
    var otherStr = others.stream()
      .filter(t -> !t.equals(target))
      .collect(Collectors.joining("\n# ---\n"));
    return "Ref:\n%s\n\nOthers:\n%s\n\nTarget:\n%s\n\nInst:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    var m = Pattern.compile("def\\s+(\\w+)").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "function";
  }
}