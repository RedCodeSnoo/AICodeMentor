package fr.uge.aicodementor.service.runner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO.TestResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@Named("C")
@SuppressWarnings("unused") // Justification: Classe injectée via CDI.
public class CRunner implements LanguageRunner {

  private static final Logger logger = LoggerFactory.getLogger(CRunner.class);
  private static final int TIMEOUT_SEC = 5;

  private static final Pattern GCC_ERROR_PATTERN = Pattern.compile(".*solution\\.c:(\\d+):(\\d+):\\s*(.*)");
  private static final Pattern FUNC_NAME_PATTERN = Pattern.compile("void\\s+([a-zA-Z0-9_]+)\\s*\\(");
  private static final String C_HEADERS = """
          #include <stdio.h>
          #include <stdlib.h>
          #include <string.h>
          #include <math.h>
          #include <stdbool.h>
          #include <ctype.h>
          #include <limits.h>
          
          """;
  // MODIFICATION MAJEURE ICI DANS LE PRINT_ESCAPED
  private static final String HARNESS_CODE = """
          int current_passed = 1; char current_msg[512];
          void my_assert_fail(const char* expr) { current_passed = 0; snprintf(current_msg, 512, "Assertion failed: %s", expr); }
          
          void check_int(long long a, long long e) { if (a!=e) { current_passed=0; snprintf(current_msg,512,"Attendu: %lld, Reçu: %lld",e,a); } }
          void check_double(double a, double e) { if (fabs(a-e)>0.0001) { current_passed=0; snprintf(current_msg,512,"Attendu: %f, Reçu: %f",e,a); } }
          void check_str(const char* a, const char* e) { if (strcmp(a,e)!=0) { current_passed=0; snprintf(current_msg,512,"Attendu: \\"%s\\", Reçu: \\"%s\\"",e,a); } }
          void check_ptr(void* a, void* e) { if (a!=e) { current_passed=0; snprintf(current_msg,512,"Pointeur attendu: %p, Reçu: %p",e,a); } }
          
          #define assert_eq(act, ...) _Generic((act), \\
            int:check_int, long:check_int, long long:check_int, \\
            double:check_double, \\
            char*:check_str, \\
            default:check_ptr \\
          )(act, __VA_ARGS__); if(!current_passed) return;
          
          #define assert(expr) if(!(expr)) { my_assert_fail(#expr); return; }
          
          // FIX JSON: Echappement manuel des caractères interdits en JSON (", \\n, \\r)
          void print_escaped(const char* s) {
              while(*s) {
                  if(*s == '"') printf("\\\\\\\"");
                  else if(*s == '\\n') printf(" "); // Remplace saut de ligne par espace
                  else if(*s == '\\r') ;          // Ignore retour chariot
                  else putchar(*s);
                  s++;
              }
          }
          """;
  private static final String MAIN_TEST_BLOCK_TEMPLATE =
          "{ current_passed=1; strcpy(current_msg,\"OK\"); %s(); " +
                  "printf(\"{\\\"name\\\":\\\"%s\\\", \\\"passed\\\":%%s, \\\"msg\\\":\\\"\", current_passed?\"true\":\"false\"); " +
                  "print_escaped(current_msg); printf(\"\\\"}\"); }%n";
  private final ObjectMapper mapper = new ObjectMapper();

  @Override
  public SubmissionResultDTO execute(String studentCode, List<TestCase> tests) {
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(tests);
    if (tests.isEmpty()) {
      return new SubmissionResultDTO(false, "ERROR", "Aucun test.", List.of());
    }
    Path tempDir = null;
    try {
      tempDir = Files.createTempDirectory("aicodementor_c_");
      return processExecution(tempDir, studentCode, tests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SubmissionResultDTO(false, "INTERRUPTED", "Exécution interrompue.", List.of());
    } catch (IOException e) {
      logger.error("Erreur exécution C", e);
      return new SubmissionResultDTO(false, "SYSTEM_ERROR", "Erreur C: " + e.getMessage(), List.of());
    } finally {
      deleteDirectory(tempDir);
    }
  }

  private SubmissionResultDTO processExecution(Path dir, String code, List<TestCase> tests) throws IOException, InterruptedException {
    var generated = generateFullSource(code, tests);
    var sourcePath = dir.resolve("solution.c");
    Files.writeString(sourcePath, generated.content(), StandardCharsets.UTF_8);

    var compileResult = compile(dir, sourcePath, dir.resolve("solution"), generated.lineOffset(), code.lines().count());
    if (compileResult != null) return compileResult;

    return runBinary(dir, tests);
  }

  private SubmissionResultDTO compile(Path dir, Path source, Path exe, int offset, long studentCodeLines) throws IOException, InterruptedException {
    var errorLog = dir.resolve("compile_error.log").toFile();
    var pb = new ProcessBuilder("gcc", source.toString(), "-o", exe.toString(), "-lm", "-std=c11", "-fno-diagnostics-show-caret", "-fmax-errors=10");
    pb.directory(dir.toFile());
    pb.redirectErrorStream(true);
    pb.redirectOutput(errorLog);

    var p = pb.start();
    if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() != 0) {
      var errors = Files.readString(errorLog.toPath(), StandardCharsets.UTF_8);
      return new SubmissionResultDTO(false, "COMPILATION_ERROR", cleanGccError(errors, offset, studentCodeLines), List.of());
    }
    return null;
  }

  private SubmissionResultDTO runBinary(Path dir, List<TestCase> tests) throws IOException, InterruptedException {
    var log = dir.resolve("run.log").toFile();
    var pb = new ProcessBuilder(dir.resolve("solution").toAbsolutePath().toString());
    pb.directory(dir.toFile());
    pb.redirectOutput(log);

    var p = pb.start();
    if (!p.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)) {
      p.destroyForcibly();
      return new SubmissionResultDTO(false, "TIMEOUT", "⏱️ Temps écoulé.", List.of());
    }
    return parseOutput(Files.readString(log.toPath(), StandardCharsets.UTF_8), tests);
  }

  private GeneratedScript generateFullSource(String code, List<TestCase> tests) {
    var sb = new StringBuilder();
    sb.append(C_HEADERS);
    sb.append(HARNESS_CODE);

    var offset = (int) sb.toString().lines().count() + 1;

    sb.append("// --- STUDENT ---\n").append(code).append("\n\n");
    sb.append("// --- TESTS ---\n");
    tests.forEach(t -> sb.append(t.getJunitCode()).append("\n"));

    appendMain(sb, tests);

    return new GeneratedScript(sb.toString(), offset);
  }

  private void appendMain(StringBuilder sb, List<TestCase> tests) {
    sb.append("\nint main() { printf(\"###RESULT_START###\\n[\");\n");
    var first = true;
    for (var test : tests) {
      var name = extractTestMethodName(test.getJunitCode());
      if ("unknown".equals(name)) continue;
      if (!first) sb.append("  printf(\",\");\n");
      first = false;
      sb.append(String.format(MAIN_TEST_BLOCK_TEMPLATE, name, name));
    }
    sb.append("printf(\"]\\n###RESULT_END###\\n\"); return 0; }\n");
  }

  private String cleanGccError(String raw, int offset, long studentLines) {
    if (raw == null) return "";
    var sb = new StringBuilder();

    raw.lines().forEach(line -> {
      if (isNoise(line)) return;
      var matcher = GCC_ERROR_PATTERN.matcher(line);
      if (matcher.find()) {
        appendFriendlyError(sb, matcher, offset, studentLines);
      } else if (line.contains("error:") && !line.contains("solution.c")) {
        sb.append("Erreur Générale : ").append(line).append("\n");
      }
    });

    if (sb.isEmpty()) return "Erreur de compilation inconnue (Vérifiez la syntaxe).";
    return sb.toString().trim();
  }

  private boolean isNoise(String line) {
    return line.contains("in definition of macro") || line.contains("note:");
  }

  private void appendFriendlyError(StringBuilder sb, java.util.regex.Matcher m, int offset, long maxLines) {
    try {
      var lineNum = Integer.parseInt(m.group(1)) - offset;
      var msg = m.group(3);
      if (lineNum > 0 && lineNum <= maxLines + 1) {
        sb.append("Ligne ").append(lineNum).append(": ").append(msg).append("\n");
      } else {
        sb.append("Erreur Test/Système (Ligne ").append(lineNum).append("): ").append(msg).append("\n");
      }
    } catch (NumberFormatException ignored) {
    }
  }

  private SubmissionResultDTO parseOutput(String out, List<TestCase> tests) {
    try {
      var json = extractJsonResult(out);
      var type = mapper.getTypeFactory().constructCollectionType(List.class, RawResult.class);
      List<RawResult> res = mapper.readValue(json, type);
      return mapResults(res, tests);
    } catch (JsonProcessingException | IllegalArgumentException e) {
      return new SubmissionResultDTO(false, "PARSE_ERROR", "Erreur lecture résultats C", List.of());
    }
  }

  private String extractJsonResult(String out) {
    var start = out.indexOf("###RESULT_START###");
    var end = out.indexOf("###RESULT_END###");
    if (start == -1 || end == -1) throw new IllegalArgumentException("Balises manquantes");
    return out.substring(start + 18, end).trim();
  }

  private SubmissionResultDTO mapResults(List<RawResult> raw, List<TestCase> tests) {
    var map = tests.stream()
            .filter(t -> extractTestMethodName(t.getJunitCode()) != null)
            .collect(Collectors.toMap(t -> extractTestMethodName(t.getJunitCode()), t -> t, (e, _) -> e));

    var dtos = raw.stream().map(r -> {
      var tc = map.get(r.name());
      var code = (tc != null && tc.isVisible()) ? tc.getJunitCode() : null;
      var id = (tc != null) ? tc.getId() : null;
      return new TestResultDTO(id, r.name(), r.passed(), r.msg(), null, code);
    }).toList();

    var ok = !dtos.isEmpty() && dtos.stream().allMatch(TestResultDTO::passed);
    return new SubmissionResultDTO(ok, ok ? "SUCCESS" : "FAILED", ok ? "Bravo" : "Echec", dtos);
  }

  private String extractTestMethodName(String code) {
    if (code == null) return null;
    var m = FUNC_NAME_PATTERN.matcher(code);
    return m.find() ? m.group(1) : null;
  }

  private void deleteDirectory(Path path) {
    if (path == null) return;
    try (var walk = Files.walk(path)) {
      walk.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(f -> {
        if (!f.delete()) logger.debug("Fichier non supprimé: {}", f);
      });
    } catch (IOException ignored) {
    }
  }

  private record GeneratedScript(String content, int lineOffset) {
  }

  private record RawResult(String name, boolean passed, String msg) {
  }
}