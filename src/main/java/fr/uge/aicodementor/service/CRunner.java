package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO.TestResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("C")
public class CRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(CRunner.class);
  private static final int TIMEOUT_SEC = 5;
  private final ObjectMapper mapper = new ObjectMapper();

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    if (tests.isEmpty()) return new SubmissionResultDTO(false, "ERROR", "Aucun test.", List.of());

    logger.info("⚙️ Exécution C : {} tests", tests.size());
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_c_");
      return processExecution(tempDir, studentCode, tests);
    } catch (Exception e) {
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur C: " + e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws Exception {
    Path sourcePath = dir.resolve("solution.c");
    Path exePath = dir.resolve("solution");

    Files.writeString(sourcePath, generateFullSource(code, tests), StandardCharsets.UTF_8);

    SubmissionResultDTO compileResult = compile(dir, sourcePath, exePath);
    if (compileResult != null) return compileResult;

    ProcessBuilder pb = new ProcessBuilder(exePath.toAbsolutePath().toString());
    pb.directory(dir.toFile());
    File logFile = dir.resolve("run.log").toFile();
    pb.redirectErrorStream(true);
    pb.redirectOutput(logFile);

    Process process = pb.start();
    if (!process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      process.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé (boucle infinie ?).", List.of());
    }

    String output = Files.readString(logFile.toPath(), StandardCharsets.UTF_8);
    return parseOutput(output, tests);
  }

  private SubmissionResultDTO compile(Path dir, Path source, Path exe) throws IOException, InterruptedException {
    ProcessBuilder pb = new ProcessBuilder("gcc", source.toString(), "-o", exe.toString(), "-lm", "-std=c11");
    pb.directory(dir.toFile());
    File errorLog = dir.resolve("compile_error.log").toFile();
    pb.redirectErrorStream(true);
    pb.redirectOutput(errorLog);

    Process p = pb.start();
    p.waitFor(5, TimeUnit.SECONDS);

    if (p.exitValue() != 0) {
      String errors = Files.readString(errorLog.toPath(), StandardCharsets.UTF_8);
      errors = errors.replace(source.toString(), "solution.c");
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", "Erreur de compilation GCC :\n" + errors, List.of());
    }
    return null;
  }

  private String generateFullSource(String code, List<TestCase> tests) {
    StringBuilder sb = new StringBuilder();

    // --- 1. En-têtes ---
    sb.append("#include <stdio.h>\n");
    sb.append("#include <stdlib.h>\n");
    sb.append("#include <string.h>\n");
    sb.append("#include <math.h>\n");
    sb.append("#include <stdbool.h>\n\n");

    // --- 2. Mini-Framework de Test ---
    sb.append("""
      // --- HARNESS DE TEST ---
      int current_passed = 1;
      char current_msg[512];

      void my_assert_fail(const char* expr) {
          current_passed = 0;
          snprintf(current_msg, 512, "Assertion failed: %s", expr);
      }

      // Fonctions de comparaison typées
      void check_int(long long actual, long long expected) {
          if (actual != expected) {
              current_passed = 0;
              snprintf(current_msg, 512, "Attendu: %lld, Reçu: %lld", expected, actual);
          }
      }
      void check_double(double actual, double expected) {
          if (fabs(actual - expected) > 0.0001) {
              current_passed = 0;
              snprintf(current_msg, 512, "Attendu: %f, Reçu: %f", expected, actual);
          }
      }
      void check_str(const char* actual, const char* expected) {
          if (strcmp(actual, expected) != 0) {
              current_passed = 0;
              snprintf(current_msg, 512, "Attendu: \\"%s\\", Reçu: \\"%s\\"", expected, actual);
          }
      }
      void check_char(char actual, char expected) {
          if (actual != expected) {
              current_passed = 0;
              snprintf(current_msg, 512, "Attendu: '%c', Reçu: '%c'", expected, actual);
          }
      }

      // Macro _Generic pour le polymorphisme
      #define assert_eq(act, ...) do { \\
            _Generic((act), \\
                int: check_int, \\
                long: check_int, \\
                long long: check_int, \\
                double: check_double, \\
                float: check_double, \\
                char*: check_str, \\
                const char*: check_str, \\
                char: check_char, \\
                default: check_int \\
            )((long long)(act), (long long)(__VA_ARGS__)); \\
            if (!current_passed) return; \\
        } while(0)

      #define assert(expr) if(!(expr)) { my_assert_fail(#expr); return; }
    
      // Utils JSON
      void print_escaped(const char* s) {
          if (!s) return;
          while (*s) {
              switch (*s) {
                  case '"':  printf("\\\\\\\""); break;
                  case '\\\\': printf("\\\\\\\\"); break;
                  case '\\n': printf(" "); break;
                  default:
                      if ((unsigned char)*s < 32) printf("?");
                      else putchar(*s);
              }
              s++;
          }
      }
    """).append("\n");

    // --- 3. Code Étudiant ---
    sb.append("// --- STUDENT CODE ---\n");
    sb.append(code).append("\n\n");

    // --- 4. Tests ---
    sb.append("// --- TESTS ---\n");
    for (TestCase t : tests) {
      sb.append(t.getJunitCode()).append("\n");
    }

    // --- 5. Main ---
    sb.append("\nint main() {\n");
    sb.append("  printf(\"###RESULT_START###\\n[\");\n");

    for (int i = 0; i < tests.size(); i++) {
      String funcName = "test" + (i + 1);
      sb.append(String.format("""
          {
             current_passed = 1;
             strcpy(current_msg, "OK");
             %s();
             if (%d > 0) printf(",");
             printf("{\\"name\\":\\"%s\\", \\"passed\\":%%s, \\"msg\\":\\"", current_passed ? "true" : "false");
             print_escaped(current_msg);
             printf("\\"}");
          }
        """, funcName, i, funcName));
    }

    sb.append("\n  printf(\"]\\n###RESULT_END###\\n\");\n");
    sb.append("  return 0;\n");
    sb.append("}\n");

    return sb.toString();
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    String jsonDebug = "";
    try {
      int start = out.indexOf("###RESULT_START###");
      int end = out.indexOf("###RESULT_END###");
      if (start == -1 || end == -1) {
        return new SubmissionResultDTO(false, "RUNTIME_ERROR", "Sortie corrompue (Segmentation Fault ?) :\n" + out, List.of());
      }

      jsonDebug = out.substring(start + 18, end).trim();
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> results = mapper.readValue(jsonDebug, type);

      return mapResults(results, tests);

    } catch (Exception e) {
      String errorMsg = "Erreur lecture résultats C: " + e.getMessage();
      if (!jsonDebug.isEmpty()) errorMsg += "\nJSON reçu: " + jsonDebug;
      return new SubmissionResultDTO(false, "PARSE_ERROR", errorMsg, List.of());
    }
  }

  private SubmissionResultDTO mapResults(List<RawResult> rawResults, List<TestCase> tests) {
    Map<String, TestCase> testMap = tests.stream()
      .collect(Collectors.toMap(
        t -> extractTestMethodName(t.getJunitCode()),
        t -> t,
        (existing, replacement) -> existing
      ));

    List<TestResultDTO> dtos = rawResults.stream().map(r -> {
      TestCase tc = testMap.get(r.name());
      String code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      Long id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    boolean success = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(success, success ? "SUCCESS" : "FAILED", success ? "Bravo !" : "Echec.", dtos);
  }

  private String extractTestMethodName(String code) {
    var m = Pattern.compile("void\\s+(test\\d+)").matcher(code);
    return m.find() ? m.group(1) : "unknown";
  }

  private void deleteDirectory(Path path) {
    if (path == null) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
    } catch (IOException ignored) {}
  }

  private record RawResult(String name, boolean passed, String msg) {}
}