package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class JavaLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final String IMPLICIT_IMPORTS = """
    CONTEXT - EXECUTION ENVIRONMENT:
    The code runs in a class where these imports are ALREADY present.
    DO NOT re-import them. USE THEM DIRECTLY.
    import java.util.*; import java.util.stream.*; import java.util.function.*;
    import java.util.regex.*; import java.math.*; import java.lang.reflect.*;
    import static java.lang.Math.*; import static java.util.Objects.*;
    import static java.util.Arrays.*; import static java.util.Collections.*;
    import static org.junit.jupiter.api.Assertions.*;
    
    MANDATORY RULES:
    1. NULL CHECK: Use 'requireNonNull(param)' (statically imported). NEVER use 'if (param == null)'.
    2. INTERFACES: Use 'List', 'Map', 'Set' in signatures. NEVER 'ArrayList', 'HashMap'.
    """;

  @Override
  public String getSolutionPrompt() {
    return IMPLICIT_IMPORTS + """
      \nTask: Write the COMPLETE Java implementation.
      
      CRITICAL STRUCTURE RULES:
      1. DECIDE: Is the object Mutable? (Setters, add/remove methods) -> USE 'public static class'.
      2. DECIDE: Is the object Immutable? (Data carrier only) -> USE 'public static record'.
      3. INCLUDE the Class/Record definition fully at the top.
      4. DO NOT wrap everything in a 'public class Solution'. Just output the static members.
      
      LINKED LIST / RECURSIVE DATA RULES:
      1. EMPTY INPUTS: Handle 'null' heads/roots gracefully. DO NOT use 'requireNonNull(head)' if the list is allowed to be empty.
      2. PASS-BY-VALUE: If a method modifies the list structure (add/remove) taking a 'Node' as parameter:
         - IT MUST RETURN 'Node' (the new head).
         - DO NOT use 'void' (impossible to update a null reference from caller).
         - Example: 'Node append(Node head, int val)' instead of 'void append(...)'.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return IMPLICIT_IMPORTS + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d JUnit 5 test methods for the provided code.
      
      CRITICAL RULES:
      1. Output ONLY the @Test methods directly. NO CLASS.
      2. FORBIDDEN: Do NOT use the 'assert' keyword. Use 'assertEquals', 'assertTrue', etc.
      3. SCOPE & INSTANTIATION:
         - Instantiate classes if methods are not static.
         - Access inner classes via 'Outer.Inner' or use the container's API.
      4. API STRICTNESS (CRITICAL):
         - READ THE CODE. DO NOT CALL METHODS THAT DO NOT EXIST (e.g. 'size()', 'isEmpty()', 'toString()') unless they are explicitly defined in the student code.
         - CHECK RETURN TYPES. If a method is 'void' (e.g. 'display()'), DO NOT assign it to a variable or assert its result. Call it only for side effects or no-crash check.
         - IF NO GETTERS: Verify state by accessing public fields directly (e.g. traverse 'head.next' to count nodes manually instead of calling 'size()').
      5. COMPATIBILITY:
         - If param is 'List', use 'List.of(...)'.
         - If param is 'ArrayList', use 'new ArrayList<>(List.of(...))'.
      """.formatted(count);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        """
        Role: Java Architect.
        Task: Modify the skeleton/signature based on instructions.
        CRITICAL RULES:
        1. OUTPUT CODE ONLY (No conversational text).
        2. DO NOT IMPLEMENT METHODS. Use dummy bodies: { return 0; } or { return null; } or {}.
        3. If using Class/Record, include it fully defined.
        """,
        "Current Skeleton:\n%s\nInstruction:\n%s".formatted(content, inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n// ---\n", ctx.existingTests());
        var usr = """
          Signature (includes Helpers if any):
          %s
          
          Existing Tests (MUST PASS):
          %s
          
          Current Code:
          %s
          
          Instruction:
          %s
          """.formatted(ctx.signature(), tests, content, inst);

        yield new ModificationPrompt(
          IMPLICIT_IMPORTS + "\nTask: Update code. OUTPUT FULL CODE (Helpers + Method). NO OUTER CLASS WRAPPER.",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        IMPLICIT_IMPORTS + "\nRole: QA Engineer. Task: Modify JUnit test. Output ONLY the @Test method. USE assertEquals, NOT assert.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = IMPLICIT_IMPORTS + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new JUnit 5 test method for method '%s'.
          Output ONLY the @Test method. USE assertEquals(expected, actual).
          """.formatted(name);
        var usr = "Reference Solution:\n%s\n\nExisting Tests:\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type non supporté : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    code = code.replaceAll("```java", "").replaceAll("```", "").trim();

    if ("SOLUTION".equals(type)) {
      return code;
    }

    if ("ADD_TEST".equals(type) || "TEST".equals(type)) {
      return code.replaceAll("import .*?;", "").trim();
    }
    return code;
  }

  @Override
  public List<TestCaseDTO> parseTests(String code) {
    code = cleanWrapper(code);
    var tests = new ArrayList<TestCaseDTO>();
    var parts = code.split("@Test");

    for (var part : parts) {
      if (part.isBlank() || !part.contains("void ")) continue;
      var t = "@Test\n" + part.trim();

      t = t.replaceAll("assert\\s+(.*?)\\s*==\\s*(.*?);", "assertEquals($2, $1);");

      long open = t.chars().filter(c -> c == '{').count();
      long close = t.chars().filter(c -> c == '}').count();
      if (close < open) {
        t += "\n}";
      }
      tests.add(new TestCaseDTO(t, true));
    }
    if (tests.isEmpty() && !code.isBlank()) {
      tests.add(new TestCaseDTO(code, true));
    }
    return tests;
  }

  private String formatTestUserPrompt(String target, String sol, List<String> others, String inst) {
    var otherStr = others.stream()
      .filter(t -> !t.equals(target))
      .collect(Collectors.joining("\n---\n"));
    return "Ref:\n%s\n\nOthers:\n%s\n\nTarget:\n%s\n\nInst:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    var m = Pattern.compile("(\\w+)\\s*\\(").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "method";
  }
}