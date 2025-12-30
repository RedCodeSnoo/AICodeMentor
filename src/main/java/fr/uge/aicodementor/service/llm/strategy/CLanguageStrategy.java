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
public class CLanguageStrategy implements
        SolutionPromptProvider,
        TestPromptProvider,
        TestParser,
        ModificationPromptProvider,
        CodeCleaner {

  private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("(\\w+)\\s*\\(");
  private static final String C_CONTEXT = """
          CONTEXT - EXECUTION ENVIRONMENT:%n\
          GCC Compiler (Linux/Standard C11).%n\
          Standard libraries (<stdio.h>, <stdlib.h>, <string.h>, <math.h>, <stdbool.h>, <ctype.h>) are implicitly included.%n\
          %n\
          MANDATORY RULES:%n\
          1. SYNTAX: Standard C99 or C11.%n\
          2. DATA STRUCTURES:%n\
             - ALWAYS use 'typedef' for structs.%n\
             - CRITICAL: The Solution Code MUST contain the struct definition (typedef struct ...) at the very top.%n\
             - CHECK STRUCT FIELDS: Use the EXACT names from the solution (e.g. 'data' vs 'value', 'next' vs 'link').%n\
          3. ASSERTIONS:%n\
             - Use 'assert_eq(actual, expected)' (Polymorphic macro).%n\
             - Supported types: int, long, double, char* (string), AND POINTERS (Node*).%n\
             - FOR STRUCTS: Verify pointers (head, next) OR primitive fields (data). Do NOT compare full structs by value.%n\
          4. OUTPUT: RAW CODE ONLY. No Markdown. No 'main'.%n\
          """;

  @Override
  public String getSolutionPrompt() {
    return (C_CONTEXT + """
            %nTask: Write a COMPLETE C solution implementation.%n\
            %n\
            CRITICAL REQUIREMENT:%n\
            If the function signature uses a custom struct (like Node, List, Product...), YOU MUST DEFINE IT using 'typedef struct' AT THE TOP of the output.%n\
            %n\
            Format expected:%n\
            typedef struct { ... } Name;%n\
            %n\
            void functionName(...) {%n\
               ...%n\
            }%n\
            %n\
            OUTPUT ONLY THE CODE.%n\
            """).formatted();
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    Objects.requireNonNull(functionName);
    return (C_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY %d C test functions (void) for function '%s'.%n\
            %n\
            CRITICAL RULES:%n\
            1. SCAN the solution code for Struct Field names (e.g. node->val or node->data). USE THE EXACT NAME.%n\
            2. If testing a Linked List/Struct, allocate memory if needed or use stack variables.%n\
            3. Format:%n\
            void test1() {%n\
                // Setup%n\
                // Call%n\
                assert_eq(actual, expected);%n\
            }%n\
            OUTPUT ONLY THE FUNCTIONS.%n\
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
      default -> throw new IllegalArgumentException("Type non géré en C: " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    var cleanedCode = code.replaceAll("```(?:c|cpp)?", "").replace("```", "").strip();

    cleanedCode = cleanedCode.replaceAll("#include\\s+<.*?>", "").trim();

    if (cleanedCode.contains("int main")) {
      cleanedCode = cleanedCode.replaceAll("int\\s+main\\s*\\(.*?\\)\\s*\\{.*", "");
    }

    if ("SIGNATURE".equals(type) || "SOLUTION".equals(type)) {
      cleanedCode = cleanedCode.replace("...", "/* code */");
    }
    return cleanedCode.trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String rawCode) {
    var safeCode = Objects.requireNonNullElse(rawCode, "").trim();
    var testParts = safeCode.split("void\\s+test");

    var tests = Arrays.stream(testParts)
            .skip(1)
            .map(part -> "void test" + part.trim())
            .map(testBody -> new TestCaseDTO(testBody, true))
            .collect(Collectors.toCollection(ArrayList::new));

    if (tests.isEmpty() && !safeCode.isBlank()) {
      tests.add(new TestCaseDTO(safeCode, true));
    }
    return tests;
  }

  // --- PRIVATE HELPERS (PROMPTS) ---

  private ModificationPrompt createSignaturePrompt(String content, ExerciseContext context, String instruction) {
    var systemMessage = "Role: C Architect. Task: Modify function signature. RULE: If a struct is used, the output MUST include the 'typedef struct' definition followed by the function prototype. CRITICAL: OUTPUT BOTH THE STRUCT AND THE PROTOTYPE.";
    var userMessage = "Current: %s%nCode: %s%nInstruction: %s".formatted(content, context.solutionCode(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createSolutionPrompt(ExerciseContext context, String content, String instruction) {
    var testsString = String.join("\n// ---\n", context.existingTests());
    var userMessage = """
            Signature (includes Struct definition):%n\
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
            (C_CONTEXT + "%nTask: Update C code based on instruction. OUTPUT FULL CODE (Struct Definition + Function Body).").formatted(),
            userMessage
    );
  }

  private ModificationPrompt createTestPrompt(ExerciseContext context, String content, String instruction) {
    var systemMessage = (C_CONTEXT + "%nRole: QA Engineer. Task: Modify C test. RULES: 1. Test Ref Solution. 2. Output ONLY function.").formatted();
    var userMessage = formatTestUserPrompt(content, context.solutionCode(), context.existingTests(), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  private ModificationPrompt createAddTestPrompt(ExerciseContext context, String instruction) {
    var methodName = extractMethodName(context.signature());
    var systemMessage = (C_CONTEXT + """
            %nRole: QA Engineer.%n\
            Task: Write EXACTLY ONE new C test function for '%s'.%n\
            CRITICAL: ANALYZE the Solution below for struct field names (data/value/etc).%n\
            Output ONLY the function (void test_Name() { ... }).%n\
            """).formatted(methodName);

    var userMessage = "Reference Solution:%n%s%n%nExisting Tests:%n%s%n%nInstruction:%n%s".formatted(
            context.solutionCode(), String.join("\n//---\n", context.existingTests()), instruction);
    return new ModificationPrompt(systemMessage, userMessage);
  }

  // --- PRIVATE HELPERS (UTILS) ---

  private String formatTestUserPrompt(String target, String solution, List<String> otherTests, String instruction) {
    var otherTestsString = otherTests.stream()
            .filter(test -> !test.equals(target))
            .collect(Collectors.joining("\n// ---\n"));
    return "Reference Solution:%n%s%n%nOther Existing Tests:%n%s%n%nTest to Modify:%n%s%n%nInstruction:%n%s".formatted(solution, otherTestsString, target, instruction);
  }

  private String extractMethodName(String content) {
    var input = content; // Suppression explicite du null check redondant
    if (input != null && input.contains(";")) {
      input = input.substring(input.lastIndexOf(";") + 1);
    }
    var matcher = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(input, ""));
    return matcher.find() ? matcher.group(1) : "function";
  }
}