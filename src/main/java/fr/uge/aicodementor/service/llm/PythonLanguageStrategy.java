package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.service.LLMService.ExerciseContext;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class PythonLanguageStrategy implements LanguageStrategy {

  @Override
  public String getSolutionPrompt() {
    return """
            \nWrite Python 3 implementation. Markdown python.
            OUTPUT ONLY THE FUNCTION(S). NO CLASSES (unless required by algos).
            Use standard types (List, Dict, Set) from typing if signatures provided hints.
            Do not include 'if __name__ == "__main__":'.
            """;
  }

  @Override
  public String getTestPrompt(String functionName, int count) {
    return """
            \nRole: QA Engineer.
            Task: Write a standard Python 'unittest' class testing method '%s' with EXACTLY %d distinct methods.
            OUTPUT ONLY THE CLASS inheriting 'unittest.TestCase'.
            """.formatted(functionName, count);
  }

  @Override
  public ModificationPrompt getModificationPrompt(String type, ExerciseContext ctx, String content, String inst) {
    return switch (type) {
      case "SIGNATURE" -> new ModificationPrompt(
        "Role: Python Architect. Task: Modify the function signature (def ...). CONSTRAINT: The new signature MUST remain compatible with the provided Solution Body. Output ONLY the Python signature.",
        "Current Sig:\n%s\nReference Solution:\n%s\nInstruction:\n%s".formatted(content, ctx.solutionCode(), inst)
      );

      case "SOLUTION" -> {
        var tests = String.join("\n# ---\n", ctx.existingTests());
        var usr = """
                    Signature (DO NOT CHANGE):
                    %s

                    Existing Tests (MUST PASS):
                    %s

                    Current Code:
                    %s

                    Instruction:
                    %s
                    """.formatted(ctx.signature(), tests, content, inst);

        yield new ModificationPrompt(
          "\nRole: Senior Python Developer. Task: Modify code based on instruction. Constraint: FULL CODE ONLY. NO CLASS WRAPPER.",
          usr
        );
      }

      case "TEST" -> new ModificationPrompt(
        "\nRole: QA Engineer. Task: Modify the provided Python unittest method. RULES: 1. Test the Reference Solution provided. 2. Output ONLY the test method (def test_...(self):). 3. Use self.assertEqual/assertTrue.",
        formatTestUserPrompt(content, ctx.solutionCode(), ctx.existingTests(), inst)
      );

      case "ADD_TEST" -> {
        var name = extractMethodName(ctx.signature());
        var sys = """
                    \nRole: QA Engineer.
                    Task: Write EXACTLY ONE new Python unittest method for function '%s' based on the user instruction.
                    CRITICAL RULES:
                    1. Test the Reference Solution provided below.
                    2. CHECK 'Existing Tests' and DO NOT generate a duplicate test case.
                    3. Output ONLY the test method (def test_name(self): ...).
                    4. Use 'self.assertEqual(expected, actual)'.
                    5. DO NOT wrap in a class.
                    """.formatted(name);
        var usr = "Reference Solution:\n%s\n\nExisting Tests (Avoid Duplicates):\n%s\n\nInstruction:\n%s".formatted(
          ctx.solutionCode(), String.join("\n---\n", ctx.existingTests()), inst);
        yield new ModificationPrompt(sys, usr);
      }

      default -> throw new IllegalArgumentException("Type de modification non supporté en Python : " + type);
    };
  }

  @Override
  public String cleanResult(String code, String type) {
    if (code == null) return "";
    return code.replaceAll("```python", "").replaceAll("```", "").trim();
  }

  @Override
  public List<TestCaseDTO> parseTests(String code) {
    var tests = new ArrayList<TestCaseDTO>();
    if (code.contains("if __name__")) {
      code = code.substring(0, code.indexOf("if __name__"));
    }
    var parts = code.split("def\\s+test_");
    for (int i = 1; i < parts.length; i++) {
      var methodBody = "def test_" + parts[i];
      tests.add(new TestCaseDTO(methodBody.stripTrailing(), true));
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
    var m = Pattern.compile("def\\s+(\\w+)").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "function";
  }
}