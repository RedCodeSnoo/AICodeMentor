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
    CONTEXT - PYTHON EXECUTION ENVIRONMENT:%n\
    Python 3.10+.%n\
    The execution harness is PROVIDED externally.%n\
    %n\
    ABSOLUTE PROHIBITIONS (CRITICAL):%n\
    - DO NOT write 'if __name__ == "__main__"'.%n\
    - DO NOT use unittest directly.%n\
    - DO NOT define TestCase classes.%n\
    - DO NOT print anything.%n\
    - DO NOT call sys.exit().%n\
    - DO NOT redefine assert_eq.%n\
    %n\
    MANDATORY RULES:%n\
    1. Write PURE Python code only.%n\
    2. Functions and classes MUST be at top-level.%n\
    3. Tests MUST be standalone functions named test_*.%n\
    4. Assertions MUST use assert_eq(actual, expected).%n\
    """;


  @Override
  public String getSolutionPrompt() {
    return (PY_CONTEXT + """
      Task:%n\
      Write the COMPLETE Python solution.%n\
      %n\
      CRITICAL STRUCTURE RULES:%n\
      1. DO NOT write tests.%n\
      2. DO NOT write __main__ blocks.%n\
      3. If the task requires ONLY ONE function:%n\
         - OUTPUT ONLY THAT FUNCTION.%n\
      4. If a helper class is required:%n\
         - Define it BEFORE the function.%n\
      5. Output FULL code (helpers + functions).%n\
      %n\
      OUTPUT:%n\
      - Python code ONLY%n\
      - No comments%n\
      - No explanations%n\
      """).formatted();
  }


  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (PY_CONTEXT + """
      Role: QA Engineer.%n\
      %n\
      Task:%n\
      Write EXACTLY %d standalone Python test functions.%n\
      %n\
      STRICT TEST RULES:%n\
      1. Output ONLY functions named test_*.%n\
      2. DO NOT use classes.%n\
      3. DO NOT import anything.%n\
      4. DO NOT redefine solution code.%n\
      5. Use ONLY assert_eq(actual, expected).%n\
      6. If the tested function returns None:%n\
         - Only verify that no exception is raised.%n\
      %n\
      FORMAT:%n\
      def test_example():%n\
          actual = ...%n\
          expected = ...%n\
          assert_eq(actual, expected)%n\
      %n\
      OUTPUT:%n\
      ONLY test functions.%n\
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
    var systemMessage = (PY_CONTEXT + """
      Role: Python Architect.%n\
      %n\
      Task:%n\
      Modify ONLY the API signature.%n\
      %n\
      STRICT RULES:%n\
      1. DO NOT implement logic.%n\
      2. Use 'pass' for empty bodies.%n\
      3. DO NOT write tests.%n\
      4. DO NOT write __main__ blocks.%n\
      5. Output ONLY Python code.%n\
      """).formatted();

    var userMessage = """
      Context:%n\
      Description: %s%n\
      Current Solution: %s%n\
      %n\
      Current Signature:%n\
      %s%n\
      %n\
      Instruction:%n\
      %s%n\
      """.formatted(
      context.description(),
      context.solutionCode(),
      content,
      instruction
    );

    return new ModificationPrompt(systemMessage, userMessage);
  }


  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var testsString = String.join("\n# ---\n", context.existingTests());

    var systemMessage = (PY_CONTEXT + """
      Task:%n\
      Update the Python solution.%n\
      %n\
      STRICT RULES:%n\
      1. Output FULL code (helpers + main function).%n\
      2. DO NOT write tests.%n\
      3. DO NOT write '__main__' blocks.%n\
      4. DO NOT import unittest.%n\
      5. Helpers MUST come BEFORE main function.%n\
      6. Code MUST pass all existing tests.%n\
      """).formatted();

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

    return new ModificationPrompt(systemMessage, userMessage);
  }


  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var systemMessage = (PY_CONTEXT + """
      Role: QA Engineer.%n\
      %n\
      Task:%n\
      Modify a single Python test function.%n\
      %n\
      STRICT RULES:%n\
      1. Output only a single test_* function.%n\
      2. DO NOT use classes or self.%n\
      3. DO NOT import anything.%n\
      4. DO NOT redefine solution code.%n\
      5. Use ONLY assert_eq(actual, expected).%n\
      6. Do not write __main__ blocks or prints.%n\
      """).formatted();

    var userMessage = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);

    return new ModificationPrompt(systemMessage, userMessage);
  }


  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var systemMessage = (PY_CONTEXT + """
      Role: QA Engineer.%n\
      %n\
      Task:%n\
      Write EXACTLY ONE new Python test function for function '%s'.%n\
      %n\
      STRICT RULES:%n\
      - Output only a test_* function.%n\
      - Do not use classes or imports.%n\
      - Do not redefine solution code.%n\
      - Use assert_eq only.%n\
      - Do not write __main__ blocks or prints.%n\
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