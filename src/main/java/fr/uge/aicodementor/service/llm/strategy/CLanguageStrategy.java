package fr.uge.aicodementor.service.llm.strategy;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.generation.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.*;
import java.util.stream.Collectors;

@ApplicationScoped
public class CLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final String C_CONTEXT = String.join("%n",
    "CONTEXT - EXECUTION ENVIRONMENT:",
    "GCC Compiler (Linux, Standard C11).",
    "",
    "Standard libraries (<stdio.h>, <stdlib.h>, <string.h>, <math.h>,",
    "<stdbool.h>, <ctype.h>) are implicitly included.",
    "",
    "STRICT C RULES:",
    "1. SYNTAX: Standard C99 or C11 only.",
    "2. STRUCTS:",
    "   - Always define structs using 'typedef struct'.",
    "   - If a struct exists, it MUST be declared in the signature/skeleton.",
    "3. ASSERTIONS:",
    "   - NEVER use assert_eq in solution code.",
    "   - Assertions are ONLY allowed in tests.",
    "4. TESTS:",
    "   - Tests MUST be derived strictly from the solution.",
    "   - NEVER invent types, structs, or fields.",
    "5. OUTPUT:",
    "   - Raw C code only.",
    "   - No includes, no main(), no markdown."
  );

  // ------------------------------------------------------------------
  // SOLUTION PROMPT
  // ------------------------------------------------------------------

  @Override
  public String getSolutionPrompt() {
    return String.join("%n",
      C_CONTEXT,
      "",
      "TASK:",
      "Write the COMPLETE C function implementation.",
      "",
      "CRITICAL:",
      "- Do NOT include tests or assertions.",
      "- Do NOT invent structs not present in the signature.",
      "- If the signature contains a struct, reuse it exactly.",
      "",
      "OUTPUT:",
      "The function implementation ONLY."
    );
  }

  // ------------------------------------------------------------------
  // TEST PROMPT
  // ------------------------------------------------------------------

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);

    return String.join("%n",
      C_CONTEXT,
      "",
      "ROLE: QA Engineer (STRICT C MODE).",
      "",
      "TASK:",
      "Write EXACTLY " + count + " C test functions.",
      "",
      "ABSOLUTE RULES:",
      "- The reference solution is the ONLY source of truth.",
      "- Reuse EXACT types, structs, and field names from the solution.",
      "- Do NOT invent helper structs (Array, Tableau, etc.).",
      "- If the solution uses raw arrays, tests must use raw arrays.",
      "- Use assert_eq ONLY for validation.",
      "",
      "OUTPUT:",
      "ONLY the test functions (void testX())."
    );
  }

  // ------------------------------------------------------------------
  // MODIFICATION PROMPTS
  // ------------------------------------------------------------------

  @Override
  public ModificationPrompt getModificationPrompt(
    String type,
    ExerciseContext context,
    String content,
    String instruction
  ) {
    Objects.requireNonNull(type);
    Objects.requireNonNull(context);
    Objects.requireNonNull(content);
    Objects.requireNonNull(instruction);

    return switch (type) {
      case "SIGNATURE" -> createSignaturePrompt(content, context, instruction);
      case "SOLUTION" -> createSolutionPrompt(context, content, instruction);
      case "TEST" -> createTestPrompt(context, content, instruction);
      case "ADD_TEST" -> createAddTestPrompt(context, instruction);
      default -> throw new IllegalArgumentException("Unsupported C modification type: " + type);
    };
  }

  // ------------------------------------------------------------------
  // CLEANER
  // ------------------------------------------------------------------

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";

    var cleaned = code.replaceAll("```(?:c|cpp)?", "")
      .replace("```", "")
      .trim();

    cleaned = cleaned.replaceAll("#include\\s+<.*?>", "")
      .replaceAll("int\\s+main\\s*\\([^)]*\\)\\s*\\{[\\s\\S]*?}", "");

    if ("SIGNATURE".equals(type) || "SOLUTION".equals(type)) {
      cleaned = cleaned.replace("...", "/* code */");
    }

    return cleaned.trim();
  }

  // ------------------------------------------------------------------
  // TEST PARSER
  // ------------------------------------------------------------------

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var code = Objects.requireNonNullElse(rawCode, "").trim();
    if (code.isBlank()) return List.of();

    var parts = code.split("void\\s+test");

    var tests = Arrays.stream(parts)
      .skip(1)
      .map(part -> "void test" + part.trim())
      .map(testCode -> new TestCaseDTO(testCode, true))
      .collect(Collectors.toCollection(ArrayList::new));

    if (tests.isEmpty()) {
      tests.add(new TestCaseDTO(code, true));
    }

    return tests;
  }

  // ------------------------------------------------------------------
  // PRIVATE HELPERS
  // ------------------------------------------------------------------

  private ModificationPrompt createSignaturePrompt(
    String content,
    ExerciseContext context,
    String instruction
  ) {
    var system = String.join("%n",
      "Role: C Architect.",
      "Task: Modify the function signature.",
      "",
      "RULES:",
      "- Include typedef struct ONLY if strictly necessary.",
      "- Do NOT invent unused types.",
      "- Output the signature ONLY."
    );

    var user = String.join("%n",
      "Current Signature:",
      content,
      "",
      "Existing Solution:",
      context.solutionCode(),
      "",
      "Instruction:",
      instruction
    );

    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createSolutionPrompt(
    ExerciseContext context,
    String content,
    String instruction
  ) {
    var system = String.join("%n",
      C_CONTEXT,
      "",
      "TASK:",
      "Update the C solution to satisfy the instruction.",
      "",
      "RULES:",
      "- Solution MUST remain compatible with existing tests.",
      "- Do NOT add asserts or test logic.",
      "- Output the FULL function implementation ONLY."
    );

    var testsCode = String.join("%n// ---%n", context.existingTests());

    var user = String.join("%n",
      "Signature (structs included if any):",
      context.signature(),
      "",
      "Existing Tests:",
      testsCode,
      "",
      "Current Solution:",
      content,
      "",
      "Instruction:",
      instruction
    );

    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createTestPrompt(
    ExerciseContext context,
    String content,
    String instruction
  ) {
    var system = String.join("%n",
      C_CONTEXT,
      "",
      "Role: QA Engineer (STRICT C MODE).",
      "",
      "RULES:",
      "- Reference solution is the ONLY source of truth.",
      "- Do NOT invent any types or structs.",
      "- Output ONLY the modified test function."
    );

    var user = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);

    return new ModificationPrompt(system, user);
  }

  private ModificationPrompt createAddTestPrompt(
    ExerciseContext context,
    String instruction
  ) {
    var system = String.join("%n",
      C_CONTEXT,
      "",
      "Role: QA Engineer (STRICT C MODE).",
      "",
      "TASK:",
      "Write EXACTLY ONE new test function.",
      "",
      "ABSOLUTE RULES:",
      "- Use ONLY types, structs, and fields from the solution.",
      "- Do NOT invent Array, Tableau, wrappers, or helpers.",
      "- Call the function exactly as implemented.",
      "",
      "OUTPUT:",
      "ONLY the test function."
    );

    var testsCode = String.join("%n//---%n", context.existingTests());

    var user = String.join("%n",
      "Reference Solution (SOURCE OF TRUTH):",
      context.solutionCode(),
      "",
      "Existing Tests:",
      testsCode,
      "",
      "Instruction:",
      instruction
    );

    return new ModificationPrompt(system, user);
  }

  private String formatTestUserPrompt(
    String target,
    String solution,
    List<String> otherTests,
    String instruction
  ) {
    var otherTestsCode = otherTests.stream()
      .filter(test -> !test.equals(target))
      .collect(Collectors.joining("%n// ---%n"));

    return String.join("%n",
      "Reference Solution:",
      solution,
      "",
      "Other Tests:",
      otherTestsCode,
      "",
      "Test to Modify:",
      target,
      "",
      "Instruction:",
      instruction
    );
  }
}
