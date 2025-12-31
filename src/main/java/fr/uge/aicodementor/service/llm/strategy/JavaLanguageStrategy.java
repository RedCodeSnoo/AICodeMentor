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
public class JavaLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("(\\w+)\\s*\\(");
  private static final Pattern ASSERT_EQ_PATTERN = Pattern.compile("assert\\s+(.*?)\\s*==\\s*(.*?);");
  private static final Pattern ASSERT_TRUE_PATTERN = Pattern.compile("assert\\s+([^=;]+);");

  private static final String IMPLICIT_IMPORTS = """
    CONTEXT - JAVA EXECUTION ENVIRONMENT:%n\
    All generated code is INJECTED INSIDE an existing class named ExerciseRunner.%n\
    ALL generated members become STATIC members of ExerciseRunner.%n\
    %n\
    ABSOLUTE PROHIBITIONS:%n\
    - NEVER declare ExerciseRunner.%n\
    - NEVER declare a top-level class.%n\
    - NEVER output 'public class', 'class Solution', etc.%n\
    %n\
    ALREADY AVAILABLE IMPORTS:%n\
    java.util.*, java.util.stream.*, java.util.function.*%n\
    java.util.regex.*, java.math.*, java.io.*, java.time.*%n\
    static java.lang.Math.*, static java.util.Objects.*%n\
    static java.util.Arrays.*, static java.util.Collections.*%n\
    org.junit.jupiter.api.*, static org.junit.jupiter.api.Assertions.*%n\
    %n\
    GLOBAL STRUCTURE RULES:%n\
    1. IF EXERCISE IS A FUNCTION:%n\
       - The method MUST be 'static'.%n\
    2. IF EXERCISE IS A CLASS/DATA STRUCTURE:%n\
       - The class MUST be 'static' (inner class).%n\
       - The methods INSIDE the class MUST be 'non-static'.%n\
    3. HELPER CLASSES:%n\
       - MUST be 'static'.%n\
    """;

  // ---------------------------------------------------------------------------
  // SOLUTION
  // ---------------------------------------------------------------------------

  @Override
  public String getSolutionPrompt() {
    return (IMPLICIT_IMPORTS + """
      Task:%n\
      Write the COMPLETE Java solution.%n\
      %n\
      DECISION TREE:%n\
      - Need a simple function? -> public static void/int myFunc(...) { ... }%n\
      - Need a specific Object (Node, BankAccount...)? -> public static class MyObj { public void method() { ... } }%n\
      %n\
      OUTPUT:%n\
      - Java code ONLY%n\
      - No comments%n\
      - No explanations%n\
      """).formatted();
  }

  // ---------------------------------------------------------------------------
  // TEST GENERATION
  // ---------------------------------------------------------------------------

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (IMPLICIT_IMPORTS + """
      Role: QA Engineer.%n\
      REFERENCE SOLUTION IS AUTHORITATIVE.%n\
      %n\
      CRITICAL TEST RULES:%n\
      1. Write EXACTLY %d JUnit 5 test methods.%n\
      2. Output ONLY @Test methods (NO wrapping class).%n\
      3. PREFER 'assertEquals(expected, actual)' over 'assert'.%n\
      %n\
      4. CALLING CONVENTION (CRITICAL):%n\
         - WE ARE INSIDE THE SAME CLASS.%n\
         - CALL STATIC METHODS DIRECTLY (e.g. 'myFunc()').%n\
         - DO NOT USE 'ExerciseRunner.myFunc()'.%n\
      %n\
      5. TYPE SAFETY & GENERICS (CRITICAL):%n\
         - 'var' infers 'Object' for empty collections (Set.of()), causing compilation errors.%n\
         - ALWAYS specify types for empty collections: 'Set<Integer> empty = Set.of();'%n\
         - NEVER use 'var empty = Set.of();'.%n\
      %n\
      6. MUTABILITY & COLLECTIONS (CRITICAL):%n\
         - 'Set.of()', 'List.of()' create IMMUTABLE collections.%n\
         - IF THE METHOD MODIFIES THE COLLECTION (add/remove): You MUST wrap it in a mutable implementation.%n\
         - Example: 'Set<Integer> set = new HashSet<>(Set.of(1, 2));'%n\
         - Example: 'List<String> list = new ArrayList<>(List.of("a", "b"));'%n\
      %n\
      7. ABSOLUTE PROHIBITIONS (STRICT):%n\
         - NO IMPORTS (Imports are already injected hiddenly).%n\
         - NO HELPER METHODS (Do not write 'public static ...').%n\
         - NO RE-IMPLEMENTATION of the solution code.%n\
         - NO 'main' method.%n\
      %n\
      OUTPUT:%n\
      ONLY @Test methods.%n\
      """).formatted(count);
  }

  // ---------------------------------------------------------------------------
  // MODIFICATIONS
  // ---------------------------------------------------------------------------

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext context, String content, String instruction) {
    Objects.requireNonNull(type);
    Objects.requireNonNull(context);
    Objects.requireNonNull(content);
    Objects.requireNonNull(instruction);

    return switch (type) {
      case "SIGNATURE" -> createSignaturePrompt(context, content, instruction);
      case "SOLUTION" -> createSolutionPrompt(context, content, instruction);
      case "TEST" -> createTestPrompt(context, content, instruction);
      case "ADD_TEST" -> createAddTestPrompt(context, instruction);
      default -> throw new IllegalArgumentException("Unsupported type: " + type);
    };
  }

  // ---------------------------------------------------------------------------
  // CLEANING
  // ---------------------------------------------------------------------------

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    var cleaned = code.replaceAll("```(?:java)?", "").replace("```", "").trim();
    cleaned = cleaned.replace("ExerciseRunner.", "");
    if ("TEST".equals(type) || "ADD_TEST".equals(type)) {
      cleaned = cleaned.replaceAll("(?m)^\\s*import\\s+.*?;", "");
      cleaned = cleaned.replaceAll("(?m)^\\s*package\\s+.*?;", "");
    }
    return cleaned.trim();
  }

  // ---------------------------------------------------------------------------
  // TEST PARSING
  // ---------------------------------------------------------------------------

  @Override
  public List<TestCaseDTO> parseTests(String code) {
    var safeCode = cleanWrapper(Objects.requireNonNullElse(code, ""));
    var testParts = safeCode.split("@Test");
    var tests = Arrays.stream(testParts)
      .filter(part -> !part.isBlank() && part.contains("void ") && !part.contains(" static "))
      .map(this::processTestBody)
      .map(testBody -> new TestCaseDTO(testBody, true))
      .collect(Collectors.toCollection(ArrayList::new));
    if (tests.isEmpty() && !safeCode.isBlank()) {
      if (safeCode.contains("void ") && !safeCode.contains("static ")) {
        tests.add(new TestCaseDTO(processTestBody(safeCode), true));
      }
    }
    return tests;
  }

  private String processTestBody(String rawBody) {
    var body = "@Test\n" + rawBody.trim();
    body = ASSERT_EQ_PATTERN.matcher(body).replaceAll("assertEquals($2, $1);");
    body = ASSERT_TRUE_PATTERN.matcher(body).replaceAll("assertTrue($1);");
    body = body.replace("ExerciseRunner.", "");
    return balanceBraces(body);
  }

  private String balanceBraces(String code) {
    var openCount = code.chars().filter(ch -> ch == '{').count();
    var closeCount = code.chars().filter(ch -> ch == '}').count();
    if (closeCount < openCount) {
      return code + "\n}";
    }
    return code;
  }

  // ---------------------------------------------------------------------------
  // PROMPT HELPERS
  // ---------------------------------------------------------------------------

  private ModificationPrompt createSignaturePrompt(ExerciseContext context, String currentSignature, String instruction) {
    var system = (IMPLICIT_IMPORTS + """
      Role: Java API Designer.%n\
      Task: Modify ONLY the method signature (name, parameters, return type).%n\
      %n\
      CRITICAL RULES:%n\
      1. DO NOT IMPLEMENT THE LOGIC.%n\
      2. USE A DUMMY BODY ONLY:%n\
         - For 'void': use '{}'%n\
         - For primitives: use '{ return 0; }' or '{ return false; }'%n\
         - For objects: use '{ return null; }'%n\
      3. KEEP IT CONCISE: One line per method if possible.%n\
      %n\
      EXAMPLE OUTPUT:%n\
      public static int myMethod(String s) { return 0; }%n\
      """).formatted();
    var user = """
      Context:%n\
      Description: %s%n\
      Current Solution: %s%n\
      %n\
      Target Signature:%n%s%n\
      %n\
      Instruction:%n%s%n\
      """.formatted(context.description(), context.solutionCode(), currentSignature, instruction);
    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var system = (IMPLICIT_IMPORTS + "Task: Update solution. RULES: Output FULL CODE, ensure static usage, pass tests.").formatted();
    var user = "Signature:%n%s%n%nExisting Tests:%n%s%n%nCode:%n%s%n%nInstruction:%n%s".formatted(
      context.signature(), String.join("\n---\n", context.existingTests()), content, instruction);
    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var system = (IMPLICIT_IMPORTS + """
      Role: QA Engineer. Task: Modify ONE JUnit test.%n\
      RULES:%n\
      - Output ONLY @Test method.%n\
      - CALL STATIC METHODS DIRECTLY (No 'ExerciseRunner.').%n\
      - EXPLICIT TYPES for collections (No 'var' for empty sets).%n\
      - USE MUTABLE COLLECTIONS if needed (new ArrayList<>(List.of(...))).%n\
      """).formatted();
    var user = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);
    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var system = (IMPLICIT_IMPORTS + """
      Role: QA Engineer.%n\
      Task: Write EXACTLY ONE JUnit test for '%s'.%n\
      RULES:%n\
      - CALL STATIC METHODS DIRECTLY.%n\
      - EXPLICIT TYPES for empty collections.%n\
      - USE MUTABLE COLLECTIONS if needed.%n\
      """).formatted(methodName);
    var user = "Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
      context.solutionCode(), String.join("\n---\n", context.existingTests()), instruction);
    return new ModificationPrompt(system, user);
  }

  // ---------------------------------------------------------------------------
  // UTILS
  // ---------------------------------------------------------------------------

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String instruction) {
    return "Solution:%n%s%n%nOthers:%n%s%n%nTarget:%n%s%n%nInst:%n%s".formatted(
      solution,
      otherTests.stream().filter(t -> !t.equals(target)).collect(Collectors.joining("\n---\n")),
      target,
      instruction
    );
  }

  private String extractMethodName(String content) {
    var m = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(content, ""));
    return m.find() ? m.group(1) : "method";
  }

  private String cleanWrapper(String c) {
    if (c != null && c.contains("class ") && c.indexOf('{') < c.lastIndexOf('}')) {
      return c.substring(c.indexOf('{') + 1, c.lastIndexOf('}')).trim();
    }
    return c == null ? "" : c;
  }
}