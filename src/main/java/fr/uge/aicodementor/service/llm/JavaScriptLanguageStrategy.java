package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class JavaScriptLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final String JS_CONTEXT = """
    CONTEXT - EXECUTION ENVIRONMENT:
    Node.js (Latest LTS).
    
    MANDATORY RULES:
    1. SYNTAX: Modern ES6+.
    2. ASSERTIONS: ALWAYS use 'assert.deepStrictEqual(actual, expected)'.
    """;

  @Override
  public String getSolutionPrompt() {
    return JS_CONTEXT + """
      \nTask: Write Node.js implementation.
      CRITICAL:
      1. If signature uses a class (e.g. class Node {}), INCLUDE IT FIRST.
      2. If it is a function, just write the function.
      3. OUTPUT ONLY THE CODE (Classes + Functions).
      4. DO NOT include 'Example usage', 'console.log', or 'console.assert' at the end.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return JS_CONTEXT + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d JavaScript test functions.
      
      CRITICAL RULES:
      1. ANALYZE THE CODE STRUCTURE:
         - IF CLASS: Use 'const obj = new MyClass();' then 'obj.method()'.
         - IF FUNCTION: Call 'myFunc(...)' directly.
      2. API STRICTNESS (NO JAVA SYNTAX):
         - Arrays/Strings use '.length', NOT '.size()'.
         - NO '.equals()', use '===' or deepStrictEqual.
         - NO '.isEmpty()', check length === 0.
      3. Format:
      function test1() {
          // Setup
          // Assert
          assert.deepStrictEqual(actual, expected);
      }
      OUTPUT ONLY THE FUNCTIONS.
      """.formatted(count);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: JS Architect. Task: Modify signature. If helper class needed, DEFINE IT. Output: Class + Function Sig.",
        "Current: %s\nCode: %s\nInst: %s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n// ---\n", ctx.existingTests());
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

        yield new ModificationPrompt(
          JS_CONTEXT + "\nTask: Update code. OUTPUT FULL CODE (Helpers + Function). NO USAGE EXAMPLES.",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        JS_CONTEXT + "\nRole: QA Engineer. Task: Modify JS test. Output ONLY the function.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = JS_CONTEXT + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new JS test function for '%s'.
          Format: function test_Name() { ... }
          """.formatted(name);

        var usr = "Reference Solution:\n%s\n\nExisting Tests:\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n//---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type de modification non supporté en JS : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";

    String cleaned = code
      .replaceAll("```(?:javascript|js)?", "")
      .replace("```", "")
      .strip();

    cleaned = cleaned.replaceAll("(?i)^(script|javascript|js)(\\s*:\\s*|\\s+)", "");
    cleaned = cleaned.replaceAll("const\\s+assert\\s*=\\s*require\\(['\"]assert['\"]\\);?", "");

    if ("SOLUTION".equals(type)) {
      if (cleaned.contains("// Example")) cleaned = cleaned.substring(0, cleaned.indexOf("// Example"));
      if (cleaned.contains("console.log")) cleaned = cleaned.substring(0, cleaned.indexOf("console.log"));
      if (cleaned.contains("console.assert")) cleaned = cleaned.substring(0, cleaned.indexOf("console.assert"));
    }

    if ("SIGNATURE".equals(type)) {
      cleaned = cleaned.replace("...", "/* code */").replace("{  }", "{}");
    }

    return cleaned.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var tests = new ArrayList<TestCaseDTO>();
    var parts = rawCode.split("function\\s+test");

    for (int i = 1; i < parts.length; i++) {
      String body = "function test" + parts[i].stripTrailing();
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
      .collect(Collectors.joining("\n// ---\n"));
    return "Ref:\n%s\n\nOthers:\n%s\n\nTarget:\n%s\n\nInst:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    var m = Pattern.compile("function\\s+(\\w+)").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "function";
  }
}