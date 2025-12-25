package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class CLanguageStrategy implements
  SolutionPromptProvider,
  TestPromptProvider,
  TestParser,
  ModificationPromptProvider,
  CodeCleaner {

  private static final String C_CONTEXT = """
    CONTEXT - EXECUTION ENVIRONMENT:
    GCC Compiler (Linux/Standard C11).
    Standard libraries (<stdio.h>, <stdlib.h>, <string.h>, <math.h>, <stdbool.h>, <ctype.h>) are implicitly included.
    
    MANDATORY RULES:
    1. SYNTAX: Standard C99 or C11.
    2. DATA STRUCTURES: 
       - ALWAYS use 'typedef' for structs.
       - CRITICAL: The Solution Code MUST contain the struct definition (typedef struct ...) at the very top.
       - CHECK STRUCT FIELDS: Use the EXACT names from the solution (e.g. 'data' vs 'value', 'next' vs 'link').
    3. ASSERTIONS:
       - Use 'assert_eq(actual, expected)' (Polymorphic macro).
       - Supported types: int, long, double, char* (string), AND POINTERS (Node*).
       - FOR STRUCTS: Verify pointers (head, next) OR primitive fields (data). Do NOT compare full structs by value.
    4. OUTPUT: RAW CODE ONLY. No Markdown. No 'main'.
    """;

  @Override
  public String getSolutionPrompt() {
    return C_CONTEXT + """
      \nTask: Write a COMPLETE C solution implementation.
      
      CRITICAL REQUIREMENT:
      If the function signature uses a custom struct (like Node, List, Product...), YOU MUST DEFINE IT using 'typedef struct' AT THE TOP of the output.
      
      Format expected:
      typedef struct { ... } Name;
      
      void functionName(...) {
         ...
      }
      
      OUTPUT ONLY THE CODE.
      """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return C_CONTEXT + """
      \nRole: QA Engineer.
      Task: Write EXACTLY %d C test functions (void) for function '%s'.
      
      CRITICAL RULES:
      1. SCAN the solution code for Struct Field names (e.g. node->val or node->data). USE THE EXACT NAME.
      2. If testing a Linked List/Struct, allocate memory if needed or use stack variables.
      3. Format: 
      void test1() { 
          // Setup
          // Call
          assert_eq(actual, expected); 
      }
      OUTPUT ONLY THE FUNCTIONS.
      """.formatted(count, functionName);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: C Architect. Task: Modify function signature. RULE: If a struct is used, the output MUST include the 'typedef struct' definition followed by the function prototype. CRITICAL: OUTPUT BOTH THE STRUCT AND THE PROTOTYPE.",
        "Current: %s\nCode: %s\nInstruction: %s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n// ---\n", ctx.existingTests());
        var usr = """
          Signature (includes Struct definition):
          %s
          
          Existing Tests (MUST PASS):
          %s
          
          Current Code:
          %s
          
          Instruction:
          %s
          """.formatted(ctx.signature(), tests, content, inst);

        yield new ModificationPrompt(
          C_CONTEXT + "\nTask: Update C code based on instruction. OUTPUT FULL CODE (Struct Definition + Function Body).",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        C_CONTEXT + "\nRole: QA Engineer. Task: Modify C test. RULES: 1. Test Ref Solution. 2. Output ONLY function.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = C_CONTEXT + """
          \nRole: QA Engineer.
          Task: Write EXACTLY ONE new C test function for '%s'.
          CRITICAL: ANALYZE the Solution below for struct field names (data/value/etc).
          Output ONLY the function (void test_Name() { ... }).
          """.formatted(name);

        var usr = "Reference Solution:\n%s\n\nExisting Tests:\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n//---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type non géré en C: " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";

    String cleaned = code
      .replaceAll("```(?:c|cpp)?", "")
      .replace("```", "")
      .strip();

    cleaned = cleaned.replaceAll("#include\\s+<.*?>", "").trim();

    if (cleaned.contains("int main")) {
      cleaned = cleaned.replaceAll("int\\s+main\\s*\\(.*?\\)\\s*\\{.*", "");
    }

    if ("SIGNATURE".equals(type) || "SOLUTION".equals(type)) {
      cleaned = cleaned.replace("...", "/* code */");
    }

    return cleaned.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var tests = new ArrayList<TestCaseDTO>();
    var parts = rawCode.split("void\\s+test");
    for (int i = 1; i < parts.length; i++) {
      String body = "void test" + parts[i].trim();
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
    return "Reference Solution:\n%s\n\nOther Existing Tests:\n%s\n\nTest to Modify:\n%s\n\nInstruction:\n%s".formatted(sol, otherStr, target, inst);
  }

  private String extractMethodName(String s) {
    if (s.contains(";")) {
      s = s.substring(s.lastIndexOf(";") + 1);
    }
    var m = Pattern.compile("(\\w+)\\s*\\(").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "function";
  }
}