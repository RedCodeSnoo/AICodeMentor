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
  private static final Pattern ASSERT_PATTERN = Pattern.compile("assert\\s+(.*?)\\s*==\\s*(.*?);");

  // Utilisation de %n\ pour éviter les \n physiques interdits par SpotBugs dans les format strings
  private static final String IMPLICIT_IMPORTS = """
          CONTEXT - EXECUTION ENVIRONMENT:%n\
          The code runs in a class where these imports are ALREADY present.%n\
          DO NOT re-import them. USE THEM DIRECTLY.%n\
          import java.util.*; import java.util.stream.*; import java.util.function.*;%n\
          import java.util.regex.*; import java.math.*; import java.lang.reflect.*;%n\
          import static java.lang.Math.*; import static java.util.Objects.*;%n\
          import static java.util.Arrays.*; import static java.util.Collections.*;%n\
          import static org.junit.jupiter.api.Assertions.*;%n\
          %n\
          MANDATORY RULES:%n\
          1. NULL CHECK: Use 'requireNonNull(param)' (statically imported). NEVER use 'if (param == null)'.%n\
          2. INTERFACES: Use 'List', 'Map', 'Set' in signatures. NEVER 'ArrayList', 'HashMap'.%n\
          """;

  @Override
  public String getSolutionPrompt() {
    // On appelle .formatted() même sans argument pour convertir les %n
    return (IMPLICIT_IMPORTS + """
            %nTask: Write the COMPLETE Java implementation.%n\
            %n\
            CRITICAL STRUCTURE RULES:%n\
            1. DECIDE: Is the object Mutable? (Setters, add/remove methods) -> USE 'public static class'.%n\
            2. DECIDE: Is the object Immutable? (Data carrier only) -> USE 'public static record'.%n\
            3. INCLUDE the Class/Record definition fully at the top.%n\
            4. DO NOT wrap everything in a 'public class Solution'. Just output the static members.%n\
            %n\
            LINKED LIST / RECURSIVE DATA RULES:%n\
            1. EMPTY INPUTS: Handle 'null' heads/roots gracefully. DO NOT use 'requireNonNull(head)' if the list is allowed to be empty.%n\
            2. PASS-BY-VALUE: If a method modifies the list structure (add/remove) taking a 'Node' as parameter:%n\
               - IT MUST RETURN 'Node' (the new head).%n\
               - DO NOT use 'void' (impossible to update a null reference from caller).%n\
               - Example: 'Node append(Node head, int val)' instead of 'void append(...)'.%n\
            """).formatted();
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (IMPLICIT_IMPORTS + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY %d JUnit 5 test methods for the provided code.%n\
            %n\
            CRITICAL RULES:%n\
            1. Output ONLY the @Test methods directly. NO CLASS.%n\
            2. FORBIDDEN: Do NOT use the 'assert' keyword. Use 'assertEquals', 'assertTrue', etc.%n\
            3. SCOPE & INSTANTIATION:%n\
               - Instantiate classes if methods are not static.%n\
               - Access inner classes via 'Outer.Inner' or use the container's API.%n\
            4. API STRICTNESS (CRITICAL):%n\
               - READ THE CODE. DO NOT CALL METHODS THAT DO NOT EXIST (e.g. 'size()', 'isEmpty()', 'toString()') unless they are explicitly defined in the student code.%n\
               - CHECK RETURN TYPES. If a method is 'void' (e.g. 'display()'), DO NOT assign it to a variable or assert its result. Call it only for side effects or no-crash check.%n\
               - IF NO GETTERS: Verify state by accessing public fields directly (e.g. traverse 'head.next' to count nodes manually instead of calling 'size()').%n\
            5. COMPATIBILITY:%n\
               - If param is 'List', use 'List.of(...)'.%n\
               - If param is 'ArrayList', use 'new ArrayList<>(List.of(...))'.%n\
            """).formatted(count);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext context, String content, String instruction) {
    Objects.requireNonNull(type);
    Objects.requireNonNull(context);
    Objects.requireNonNull(content);
    Objects.requireNonNull(instruction);

    return switch (type) {
      case "SIGNATURE" -> createSignaturePrompt(content, instruction);
      case "SOLUTION" -> createSolutionPrompt(context, content, instruction);
      case "TEST" -> createTestPrompt(context, content, instruction);
      case "ADD_TEST" -> createAddTestPrompt(context, instruction);
      default -> throw new IllegalArgumentException("Type non supporté : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    var cleanedCode = code.replaceAll("```java", "").replaceAll("```", "").trim();

    if ("SOLUTION".equals(type)) {
      return cleanedCode;
    }
    if ("ADD_TEST".equals(type) || "TEST".equals(type)) {
      return cleanedCode.replaceAll("import .*?;", "").trim();
    }
    return cleanedCode;
  }

  @Override
  public List<TestCaseDTO> parseTests(String code) {
    var safeCode = cleanWrapper(Objects.requireNonNullElse(code, ""));
    var testParts = safeCode.split("@Test");

    var tests = Arrays.stream(testParts)
            .filter(this::isValidTestPart)
            .map(this::transformToCompleteMethod)
            .map(testCode -> new TestCaseDTO(testCode, true))
            .collect(Collectors.toCollection(ArrayList::new));

    if (tests.isEmpty() && !safeCode.isBlank()) {
      tests.add(new TestCaseDTO(safeCode, true));
    }
    return tests;
  }

  // --- PRIVATE HELPERS (PROMPTS) ---

  private ModificationPrompt createSignaturePrompt(String content, String instruction) {
    var systemMessage = """
            Role: Java Architect.%n\
            Task: Modify the skeleton/signature based on instructions.%n\
            CRITICAL RULES:%n\
            1. OUTPUT CODE ONLY (No conversational text).%n\
            2. DO NOT IMPLEMENT METHODS. Use dummy bodies: { return 0; } or { return null; } or {}.%n\
            3. If using Class/Record, include it fully defined.%n\
            """;
    var userMessage = "Current Skeleton:%n%s%nInstruction:%n%s".formatted(content, instruction);
    return new ModificationPrompt(systemMessage.formatted(), userMessage);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var testsString = String.join("\n// ---\n", context.existingTests());
    var userMessage = """
            Signature (includes Helpers if any):%n\
            %s%n\
            %n\
            Existing Tests (MUST PASS):%n\
            %s%n\
            %n\
            Current Code:%n\
            %s%n\
            %n\
            Instruction:%n\
            %s%n\
            """.formatted(context.signature(), testsString, content, instruction);
    return new ModificationPrompt(
            (IMPLICIT_IMPORTS + "%nTask: Update code. OUTPUT FULL CODE (Helpers + Method). NO OUTER CLASS WRAPPER.").formatted(),
            userMessage
    );
  }

  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var systemMessage = (IMPLICIT_IMPORTS + "%nRole: QA Engineer. Task: Modify JUnit test. Output ONLY the @Test method. USE assertEquals, NOT assert.").formatted();
    var userMessage = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var systemMessage = (IMPLICIT_IMPORTS + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY ONE new JUnit 5 test method for method '%s'.%n\
            Output ONLY the @Test method. USE assertEquals(expected, actual).%n\
            """).formatted(methodName);
    var userMessage = "Reference Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
            context.solutionCode(), String.join("\n---\n", context.existingTests()), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  // --- PRIVATE HELPERS (PARSING & FORMATTING) ---

  private boolean isValidTestPart(String part) {
    return !part.isBlank() && part.contains("void ");
  }

  private String transformToCompleteMethod(String part) {
    var methodBody = "@Test\n" + part.trim();
    methodBody = ASSERT_PATTERN.matcher(methodBody).replaceAll("assertEquals($2, $1);");
    return balanceBraces(methodBody);
  }

  private String balanceBraces(String code) {
    var openCount = code.chars().filter(character -> character == '{').count();
    var closeCount = code.chars().filter(character -> character == '}').count();
    if (closeCount < openCount) {
      return code + "\n}";
    }
    return code;
  }

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String instruction) {
    var otherTestsString = otherTests.stream()
            .filter(test -> !test.equals(target))
            .collect(Collectors.joining("\n---\n"));
    return "Ref:%n%s%n%nOthers:%n%s%n%nTarget:%n%s%n%nInst:%n%s".formatted(solution, otherTestsString, target, instruction);
  }

  private String extractMethodName(String content) {
    var matcher = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(content, ""));
    return matcher.find() ? matcher.group(1) : "method";
  }

  private String cleanWrapper(String c) {
    if (c != null && c.contains("class ") && c.contains("public") && c.indexOf('{') < c.lastIndexOf('}')) {
      return c.substring(c.indexOf('{') + 1, c.lastIndexOf('}')).trim();
    }
    return c == null ? "" : c;
  }
}