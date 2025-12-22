package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.LLMService.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class JavaLanguageStrategy implements LanguageStrategy {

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
    3. OUTPUT: ONLY the Java code block. No text.
    """;

  @Override
  public String getSolutionPrompt() {
    return IMPLICIT_IMPORTS + """
      \nWrite Java implementation. Markdown java. NO TODOs.
      OUTPUT ONLY THE METHOD. NO CLASS WRAPPER. MUST be STATIC.
      STRICTLY USE: 'requireNonNull(param)' for validation.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return IMPLICIT_IMPORTS + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d JUnit 5 test methods for method '%s'.
      MANDATORY: Output ONLY the @Test methods directly. NO CLASS.
      """.formatted(count, functionName);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: Java Architect. Task: Modify the method signature. CONSTRAINT: The new signature MUST remain compatible with the provided Solution Body. Output ONLY the Java signature (static method).",
        "Current Sig:\n%s\nReference Solution:\n%s\nInstruction:\n%s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n// ---\n", ctx.existingTests());
        var usr = """
          Signature (DO NOT CHANGE):
          %s
          
          Existing Tests (MUST PASS - DO NOT BREAK):
          %s
          
          Current Code:
          %s
          
          Instruction:
          %s
          """.formatted(ctx.signature(), tests, content, inst);

        yield new ModificationPrompt(
          IMPLICIT_IMPORTS + "\nRole: Senior Java Developer. Task: Modify code based on instruction. Constraint: FULL CODE ONLY. NO CLASS WRAPPER. STATIC METHOD.",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        IMPLICIT_IMPORTS + "\nRole: QA Engineer. Task: Modify the provided JUnit test. RULES: 1. Test the Reference Solution provided. 2. Output ONLY the @Test method.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = IMPLICIT_IMPORTS + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new JUnit 5 test method for method '%s' based on the user instruction.
          CRITICAL RULES:
          1. Test the Reference Solution provided below.
          2. CHECK 'Existing Tests' and DO NOT generate a duplicate test case.
          3. Output ONLY the @Test method.
          4. Method signature: public void testName() throws Exception.
          """.formatted(name);
        var usr = "Reference Solution:\n%s\n\nExisting Tests (Avoid Duplicates):\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type de modification non supporté en Java : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    code = code.replaceAll("```java", "").replaceAll("```", "").trim();

    if ("SOLUTION".equals(type)) {
      return cleanWrapper(code);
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
      t = t.replaceAll("assert\\s+(\\w+)\\s*==\\s*([^:;]+)(?:\\s*:[^;]+)?;", "assertEquals($2, $1);");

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
    return "Reference Solution:\n%s\n\nOther Existing Tests (DO NOT COPY):\n%s\n\nTest to Modify:\n%s\n\nInstruction:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    var m = Pattern.compile("(\\w+)\\s*\\(").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "method";
  }
}