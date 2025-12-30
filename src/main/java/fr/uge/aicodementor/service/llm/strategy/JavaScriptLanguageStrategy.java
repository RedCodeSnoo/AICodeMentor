package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
          CONTEXT - EXECUTION ENVIRONMENT:%n\
          Node.js (Latest LTS).%n\
          %n\
          MANDATORY RULES:%n\
          1. SYNTAX: Modern ES6+.%n\
          2. ASSERTIONS: ALWAYS use 'assert.deepStrictEqual(actual, expected)'.%n\
          """;

  @Override
  public String getSolutionPrompt() {
    return (JS_CONTEXT + """
            %nTask: Write Node.js implementation.%n\
            CRITICAL:%n\
            1. If signature uses a class (e.g. class Node {}), INCLUDE IT FIRST.%n\
            2. If it is a function, just write the function.%n\
            3. OUTPUT ONLY THE CODE (Classes + Functions).%n\
            4. DO NOT include 'Example usage' at the end.%n\
            """).formatted();
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (JS_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY %d JavaScript test functions.%n\
            %n\
            CRITICAL RULES:%n\
            1. ANALYZE THE CODE STRUCTURE:%n\
               - IF CLASS: Use 'const obj = new MyClass();' then 'obj.method()'.%n\
               - IF FUNCTION: Call 'myFunc(...)' directly.%n\
            2. API STRICTNESS (NO JAVA SYNTAX):%n\
               - Arrays/Strings use '.length', NOT '.size()'.%n\
               - NO '.equals()', use '===' or deepStrictEqual.%n\
               - NO '.isEmpty()', check length === 0.%n\
            3. Format:%n\
            function test1() {%n\
                // Setup%n\
                // Assert%n\
                assert.deepStrictEqual(actual, expected);%n\
            }%n\
            OUTPUT ONLY THE FUNCTIONS.%n\
            """).formatted(count);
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
      default -> throw new IllegalArgumentException("Type de modification non supporté en JS : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";

    var cleanedCode = code
            .replaceAll("```(?:javascript|js)?", "")
            .replace("```", "")
            .strip();

    cleanedCode = cleanedCode.replaceAll("(?i)^(script|javascript|js)(\\s*:\\s*|\\s+)", "");
    cleanedCode = cleanedCode.replaceAll("const\\s+assert\\s*=\\s*require\\(['\"]assert['\"]\\);?", "");

    if ("SOLUTION".equals(type)) {
      return cleanSolution(cleanedCode);
    }
    if ("SIGNATURE".equals(type)) {
      return cleanedCode.replace("...", "/* code */").replace("{  }", "{}").trim();
    }
    return cleanedCode.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var safeCode = Objects.requireNonNullElse(rawCode, "").trim();
    var testParts = safeCode.split("function\\s+test");

    var tests = Arrays.stream(testParts)
            .skip(1)
            .map(part -> "function test" + part.stripTrailing())
            .map(testBody -> new TestCaseDTO(testBody, true))
            .collect(Collectors.toCollection(ArrayList::new));

    if (tests.isEmpty() && !safeCode.isBlank()) {
      tests.add(new TestCaseDTO(safeCode, true));
    }
    return tests;
  }

  // --- PRIVATE HELPERS (PROMPTS) ---

  private ModificationPrompt createSignaturePrompt(String content, ExerciseContext context, String instruction) {
    var systemMessage = "Role: JS Architect. Task: Modify signature. If helper class needed, DEFINE IT. Output: Class + Function Sig.";
    var userMessage = "Current: %s%nCode: %s%nInst: %s".formatted(content, context.solutionCode(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var testsString = String.join("\n// ---\n", context.existingTests());
    var userMessage = """
            Signature (includes Helpers):%n\
            %s%n\
            %n\
            Existing Tests:%n\
            %s%n\
            %n\
            Current Code:%n\
            %s%n\
            %n\
            Instruction:%n\
            %s%n\
            """.formatted(context.signature(), testsString, content, instruction);
    return new ModificationPrompt(
            (JS_CONTEXT + "%nTask: Update code. OUTPUT FULL CODE (Helpers + Function). NO USAGE EXAMPLES.").formatted(),
            userMessage
    );
  }

  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var systemMessage = (JS_CONTEXT + "%nRole: QA Engineer. Task: Modify JS test. Output ONLY the function.").formatted();
    var userMessage = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var systemMessage = (JS_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY ONE new JS test function for '%s'.%n\
            Format: function test_Name() { ... }%n\
            """).formatted(methodName);
    var userMessage = "Reference Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
            context.solutionCode(), String.join("\n//---\n", context.existingTests()), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  // --- PRIVATE HELPERS (CLEAN & FORMAT) ---

  private String cleanSolution(String cleanedCode) {
    var result = cleanedCode;
    if (result.contains("// Example usage")) {
      result = result.substring(0, result.indexOf("// Example usage"));
    }
    if (result.contains("// Usage")) {
      result = result.substring(0, result.indexOf("// Usage"));
    }
    return result.trim();
  }

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String instruction) {
    var otherTestsString = otherTests.stream()
            .filter(test -> !test.equals(target))
            .collect(Collectors.joining("\n// ---\n"));
    return "Ref:%n%s%n%nOthers:%n%s%n%nTarget:%n%s%n%nInst:%n%s".formatted(solution, otherTestsString, target, instruction);
  }

  private String extractMethodName(String content) {
    var matcher = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(content, ""));
    return matcher.find() ? matcher.group(1) : "function";
  }
}