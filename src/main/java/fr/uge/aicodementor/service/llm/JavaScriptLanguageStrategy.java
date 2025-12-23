package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.LLMService.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class JavaScriptLanguageStrategy implements LanguageStrategy {

  private static final String JS_CONTEXT = """
    CONTEXT - EXECUTION ENVIRONMENT:
    Node.js (Latest LTS).
    The module 'assert' is implicitly loaded: 'const assert = require("assert");'.
    DO NOT re-import it. USE IT DIRECTLY.
    
    MANDATORY RULES:
    1. SYNTAX: Modern ES6+ (Arrow functions allowed, const/let preferred).
    2. ASSERTIONS: 
       - ALWAYS use 'assert.deepStrictEqual(actual, expected)'.
       - This works for Primitives, Arrays, and Objects. It prevents reference errors.
    3. OUTPUT: ONLY the JavaScript code.
       - NO Markdown blocks (```).
       - NO 'script' label at the beginning.
       - NO placeholders like '...'.
    """;

  @Override
  public String getSolutionPrompt() {
    return JS_CONTEXT + """
      \nTask: Write a Node.js function implementation.
      OUTPUT ONLY THE FUNCTION. NO WRAPPER.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return JS_CONTEXT + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d JavaScript test functions for function '%s'.
      Format: function test1() { assert.deepStrictEqual(%s(args), expected); }
      OUTPUT ONLY THE FUNCTIONS.
      """.formatted(count, functionName, functionName);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: JS Architect. Task: Modify the function signature. CONSTRAINT: Keep it compatible with the solution body. Output ONLY the signature.",
        "Current Sig:\n%s\nReference Solution:\n%s\nInstruction:\n%s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n// ---\n", ctx.existingTests());
        var usr = """
          Signature (DO NOT CHANGE):
          %s
          
          Existing Tests (MUST PASS):
          %s
          
          Current Code:
          %s
          
          Instruction:
          %s
          """.formatted(ctx.signature(), tests, content, inst);

        yield new ModificationPrompt(
          JS_CONTEXT + "\nRole: Senior JS Developer. Task: Modify code based on instruction. Constraint: FULL CODE ONLY.",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        JS_CONTEXT + "\nRole: QA Engineer. Task: Modify the provided JS test function. RULES: 1. Test the Reference Solution. 2. Output ONLY the function.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = JS_CONTEXT + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new JS test function for '%s'.
          CRITICAL RULES:
          1. Test the Reference Solution provided below.
          2. CHECK 'Existing Tests' and DO NOT generate a duplicate test case.
          3. Use assert.deepStrictEqual for robust comparison.
          4. Output ONLY the function (function test_Name() { ... }).
          """.formatted(name);

        var usr = "Reference Solution:\n%s\n\nExisting Tests (Avoid Duplicates):\n%s\n\nInstruction:\n%s".formatted(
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
    return "Reference Solution:\n%s\n\nOther Existing Tests (DO NOT COPY):\n%s\n\nTest to Modify:\n%s\n\nInstruction:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    var m = Pattern.compile("function\\s+(\\w+)").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "function";
  }
}