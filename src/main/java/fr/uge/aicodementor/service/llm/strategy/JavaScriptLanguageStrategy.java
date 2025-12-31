package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class JavaScriptLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("function\\s+(\\w+)");

  private static final String JS_CONTEXT = """
    CONTEXT - Node.js environment:%n\
    ES6+ JavaScript.%n\
    ASSERTIONS: always use assert.deepStrictEqual(actual, expected).%n\
    NO script/usage/example blocks.%n\
    """;

  @Override
  public String getSolutionPrompt() {
    return JS_CONTEXT + """
      Task: Write ONLY the solution code (functions + helper classes).%n\
      DO NOT include usage examples or script tags.%n\
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (JS_CONTEXT + """
      Task: Write EXACTLY %d test functions for '%s'.%n\
      Format each as: function test_name() { const actual = ...; const expected = ...; assert.deepStrictEqual(actual, expected); }%n\
      OUTPUT ONLY functions, no extra code.%n\
      """).formatted(count, functionName);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext context, String content, String instruction) {
    Objects.requireNonNull(type);
    Objects.requireNonNull(context);
    Objects.requireNonNull(content);
    Objects.requireNonNull(instruction);

    return switch (type) {
      case "SIGNATURE" -> createSignaturePrompt(content, context, instruction);
      case "SOLUTION" -> createSolutionPrompt(context, content, instruction);
      case "TEST" -> createTestPrompt(context, content, instruction);
      case "ADD_TEST" -> createAddTestPrompt(context, instruction);
      default -> throw new IllegalArgumentException("Unsupported JS modification type: " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";

    String cleaned = code
      .replaceAll("(?i)^script\\s*", "")
      .replaceAll("```(?:js|javascript)?", "")
      .strip();

    cleaned = cleaned.replaceAll("const\\s+assert\\s*=\\s*require\\(['\"]assert['\"]\\);?", "");

    if ("SOLUTION".equals(type)) {
      return cleanSolution(cleaned);
    } else if ("SIGNATURE".equals(type)) {
      return cleaned.replace("...", "/* code */").replace("{  }", "{}").trim();
    }

    return cleaned.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    String safe = Objects.requireNonNullElse(rawCode, "").trim();

    if (!safe.contains("function test_")) {
      safe = convertAssertsToTestFunctions(safe);
    }

    String[] parts = safe.split("function\\s+test_");
    List<TestCaseDTO> tests = new ArrayList<>();
    for (int i = 1; i < parts.length; i++) {
      tests.add(new TestCaseDTO("function test_" + parts[i].strip(), true));
    }

    if (tests.isEmpty() && !safe.isBlank()) {
      tests.add(new TestCaseDTO(safe, true));
    }

    return tests;
  }

  // --- PRIVATE HELPERS ---

  private ModificationPrompt createSignaturePrompt(String content, ExerciseContext ctx, String inst) {
    var sys = "Role: JS Architect. Modify signature only. Include helper classes if needed.";
    var user = "Current: %s%nCode: %s%nInst: %s".formatted(content, ctx.solutionCode(), inst);
    return new ModificationPrompt(sys, user);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext ctx, String content, String inst) {
    var testsString = String.join("%n// ---%n", ctx.existingTests());
    var user = """
      Signature (includes helpers):%n\
      %s%n\
      Existing Tests:%n\
      %s%n\
      Current Code:%n\
      %s%n\
      Instruction:%n\
      %s%n\
      """.formatted(ctx.signature(), testsString, content, inst);

    var sys = JS_CONTEXT + "Task: Update code. OUTPUT FULL CODE (helpers + functions). NO usage examples.";
    return new ModificationPrompt(sys, user);
  }

  private ModificationPrompt createTestPrompt(ExerciseContext ctx, String content, String inst) {
    var sys = JS_CONTEXT + "Role: QA Engineer. Modify JS test. Output ONLY test functions.";
    var user = formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst);
    return new ModificationPrompt(sys, user);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext ctx, String inst) {
    String method = extractMethodName(ctx.signature());
    var sys = (JS_CONTEXT + "Role: QA Engineer. Write ONE new JS test function for '%s'.").formatted(method);
    var user = "Reference Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
      ctx.solutionCode(), String.join("%n// ---%n", ctx.existingTests()), inst);
    return new ModificationPrompt(sys, user);
  }

  private String cleanSolution(String code) {
    if (code.contains("// Example usage")) {
      code = code.substring(0, code.indexOf("// Example usage"));
    }
    if (code.contains("// Usage")) {
      code = code.substring(0, code.indexOf("// Usage"));
    }
    return code.trim();
  }

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String inst) {
    String others = otherTests.stream()
      .filter(t -> !t.equals(target))
      .collect(Collectors.joining("%n// ---%n"));
    return "Ref:%n%s%n%nOthers:%n%s%n%nTarget:%n%s%n%nInst:%n%s".formatted(solution, others, target, inst);
  }

  private String extractMethodName(String content) {
    var m = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(content, ""));
    return m.find() ? m.group(1) : "function";
  }

  private String convertAssertsToTestFunctions(String code) {
    StringBuilder sb = new StringBuilder();
    String[] lines = code.split("\n");
    int count = 1;
    sb.append("const assert = require('assert');%n".formatted());
    for (String line : lines) {
      if (line.contains("assert.deepStrictEqual")) {
        sb.append("function test_auto_").append(count++).append("() {%n    ").append(line.trim()).append(";%n}%n".formatted());
      }
    }
    return sb.toString();
  }
}
