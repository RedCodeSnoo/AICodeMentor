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
public class PythonLanguageStrategy implements
        SolutionPromptProvider,
        TestPromptProvider,
        TestParser,
        ModificationPromptProvider,
        CodeCleaner {

  private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("def\\s+(\\w+)");
  private static final String PY_CONTEXT = """
          CONTEXT - EXECUTION ENVIRONMENT:%n\
          Python 3.10+.%n\
          Standard libraries are available.%n\
          %n\
          MANDATORY RULES:%n\
          1. SYNTAX: Pythonic code (snake_case).%n\
          2. TESTS: Write standalone test functions named 'test_...'.%n\
             - DO NOT use a 'class'.%n\
             - USE 'assert_eq(actual, expected)' for assertions.%n\
          """;

  @Override
  public String getSolutionPrompt() {
    return (PY_CONTEXT + """
            %nTask: Write Python solution.%n\
            CRITICAL:%n\
            1. If the signature defines a helper class (e.g. 'class Node:'), YOU MUST INCLUDE IT FIRST.%n\
            2. Then write the solution function.%n\
            3. OUTPUT FULL CODE (Helper + Function). NO TESTS.%n\
            """).formatted();
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (PY_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY %d standalone test functions.%n\
            %n\
            CRITICAL RULES:%n\
            1. THE CODE IS ALREADY IMPORTED. DO NOT REDEFINE CLASSES OR FUNCTIONS.%n\
            2. ANALYZE THE CODE STRUCTURE FIRST:%n\
               - IF CLASS (OOP): You MUST instantiate it first.%n\
                 Example:%n\
                 def test_1():%n\
                     obj = MyClass()%n\
                     obj.method()%n\
                     assert_eq(obj.val, 1)%n\
               - IF GLOBAL FUNCTION: Call it directly.%n\
            3. API STRICTNESS:%n\
               - NO '.size()' method on lists/strings -> Use 'len(x)'.%n\
               - NO '.push()' on lists -> Use '.append()'.%n\
               - CHECK return types. If void, do not assert the result.%n\
            4. Format:%n\
            def test_1():%n\
                # Setup%n\
                # Action%n\
                assert_eq(actual, expected)%n\
            OUTPUT ONLY THE FUNCTIONS. NO OTHER CODE.%n\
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
      default -> throw new IllegalArgumentException("Type non géré en Python : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    var cleanedCode = code.replaceAll("```(?:python|py)?", "").replace("```", "").strip();

    if ("SOLUTION".equals(type)) {
      return cleanSolution(cleanedCode);
    }
    return cleanedCode.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var safeCode = Objects.requireNonNullElse(rawCode, "").trim();
    var testParts = safeCode.split("def\\s+test_");

    var tests = Arrays.stream(testParts)
            .skip(1)
            .map(part -> "def test_" + part.stripTrailing())
            .map(testBody -> new TestCaseDTO(testBody, true))
            .collect(Collectors.toCollection(ArrayList::new));

    if (tests.isEmpty() && !safeCode.isBlank()) {
      tests.add(new TestCaseDTO(safeCode, true));
    }
    return tests;
  }

  // --- PRIVATE HELPERS (PROMPTS) ---

  private ModificationPrompt createSignaturePrompt(String content, ExerciseContext context, String instruction) {
    var systemMessage = "Role: Python Architect. Task: Modify signature. If helper class needed, DEFINE IT. Output: Class + Def.";
    var userMessage = "Current: %s%nCode: %s%nGoal: %s".formatted(content, context.solutionCode(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var testsString = String.join("\n# ---\n", context.existingTests());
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
            (PY_CONTEXT + "%nTask: Update code. OUTPUT FULL CODE (Helpers + Function). NO TESTS.").formatted(),
            userMessage
    );
  }

  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var systemMessage = (PY_CONTEXT + "%nRole: QA Engineer. Task: Modify test. Rules: def test_...():, no self, use assert_eq.").formatted();
    var userMessage = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var systemMessage = (PY_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY ONE new Python test function for function '%s'.%n\
            Format: def test_new(): assert_eq(..., ...)%n\
            """).formatted(methodName);
    var userMessage = "Reference Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
            context.solutionCode(), String.join("\n#---\n", context.existingTests()), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  // --- PRIVATE HELPERS (CLEAN & FORMAT) ---

  private String cleanSolution(String cleanedCode) {
    var result = cleanedCode;
    if (result.contains("if __name__")) {
      result = result.substring(0, result.indexOf("if __name__"));
    }
    if (result.contains("def test_")) {
      result = result.substring(0, result.indexOf("def test_"));
    }
    return result.trim();
  }

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String instruction) {
    var otherTestsString = otherTests.stream()
            .filter(test -> !test.equals(target))
            .collect(Collectors.joining("\n# ---\n"));
    return "Ref:%n%s%n%nOthers:%n%s%n%nTarget:%n%s%n%nInst:%n%s".formatted(solution, otherTestsString, target, instruction);
  }

  private String extractMethodName(String content) {
    var matcher = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(content, ""));
    return matcher.find() ? matcher.group(1) : "function";
  }
}