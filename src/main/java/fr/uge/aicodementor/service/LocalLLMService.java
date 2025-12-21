package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.args.LogFormat;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
@SuppressWarnings("unused")
public class LocalLLMService implements LLMService {

  private static final Logger logger = LoggerFactory.getLogger(LocalLLMService.class);
  private static final int POOL_SIZE = 1;
  private static final int MAX_RETRIES = 3;
  private static final int TIMEOUT = 90;
  private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

  @Inject
  @ConfigProperty(name = "llm.model.path", defaultValue = "./models/qwen.gguf")
  private String modelPath;

  private final BlockingQueue<LlamaModel> pool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> allModels = new ArrayList<>();
  private final ReentrantLock lock = new ReentrantLock();
  private final ObjectMapper mapper = new ObjectMapper();

  @PostConstruct
  public void init() {
    logger.info("🔥 [LLM] Init pool ({}) : {}", POOL_SIZE, modelPath);

    LlamaModel.setLogger(LogFormat.TEXT, (lvl, msg) -> {
      var message = msg.trim();
      if (message.isEmpty()) return;

      if ("ERROR".equals(lvl.name()) || "WARN".equals(lvl.name())) {
        logger.warn("LLAMA: {}", message);
      }
    });

    for (var i = 0; i < POOL_SIZE; i++) {
      createAndAddModel(i);
      logger.debug("création model llm {}", i);
    }
  }

  private void createAndAddModel(int index) {
    try {
      var m = new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(999));
      pool.add(m);
      allModels.add(m);
      logger.info("✅ Instance {} (GPU).", (index + 1));
    } catch (Exception e) {
      logger.warn("⚠️ CPU fallback pour instance {}", (index + 1));
      pool.add(new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(0)));
      allModels.add(pool.peek());
    }
  }

  @PreDestroy
  public void destroy() {
    lock.lock();
    try {
      if (allModels.isEmpty()) return;
      logger.info("🛑 Arrêt LLM...");
      allModels.forEach(LlamaModel::close);
      allModels.clear();
      pool.clear();
    } finally {
      lock.unlock();
    }
  }

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt) {
    Objects.requireNonNull(prompt);
    var skel = generateSkeleton(prompt);
    var nbTests = extractTestCount(prompt);
    logger.info("⚡ Génération : {} ({} tests)", skel.title(), nbTests);

    try {
      return runGenerationTasks(skel, nbTests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      logger.warn("Génération interrompue");
      throw new LLMException("Génération interrompue", e);
    } catch (ExecutionException e) {
      throw unwrapException(e);
    }
  }

  @Override
  public String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context) {
    Objects.requireNonNull(targetType);
    Objects.requireNonNull(instruction);
    Objects.requireNonNull(currentContent);
    Objects.requireNonNull(context);
    logger.info("Modification exercise {}", targetType);

    return switch (targetType) {
      case "TITLE" -> refineTitle(currentContent, instruction);
      case "DESCRIPTION" -> refineDescription(currentContent, instruction);
      case "SIGNATURE" -> refineSignature(currentContent, context.solutionCode(), instruction);
      case "SOLUTION" -> refineSolution(currentContent, context.signature(), instruction);
      case "TEST" -> refineTest(currentContent, context.solutionCode(), context.existingTests(), instruction);
      case "ADD_TEST" -> generateNewTest(context.signature(), context.solutionCode(), context.existingTests(), instruction);
      default -> throw new IllegalArgumentException("Type de modification inconnu : " + targetType);
    };
  }

  // --- LOGIQUE INTERNE DE MODIFICATION ---

  private String refineTitle(String cur, String inst) {
    var raw = queryRaw("Rename exercise in French. Max 10 words. OUTPUT ONLY TITLE.",
      "Title: " + cur + "\nInstruction: " + inst, 128, 0.7f);

    return cleanFiller(raw)
      .replaceAll("(?i)^(titre|title)\\s*:\\s*", "")
      .replace("\"", "")
      .trim();
  }

  private String refineDescription(String cur, String inst) {
    return cleanFiller(queryRaw("Rewrite text in French. Output ONLY new text.",
      "Original:\n" + cur + "\nInstruction:\n" + inst, 1024, 0.7f)).replace("```", "").trim();
  }

  private String refineSignature(String curSig, String solution, String inst) {
    var prompt = """
        Role: Java Architect.
        Task: Modify the method signature.
        CONSTRAINT: The new signature MUST remain compatible with the provided Solution Body.
        Output ONLY the Java signature (static method).
        """;
    var usr = String.format("Current Sig:\n%s\nReference Solution:\n%s\nInstruction:\n%s", curSig, solution, inst);
    return extractJava(cleanFiller(queryRaw(prompt, usr, 256, 0.2f))).replace(";", "").trim();
  }

  private String refineSolution(String code, String sig, String inst) {
    var usr = String.format("Signature (DO NOT CHANGE):\n%s\nCurrent Code:\n%s\nInstruction:\n%s", sig, code, inst);
    return cleanWrapper(extractJava(queryRaw(IMPLICIT_IMPORTS + PROMPT_REFINE_SOL, usr, 2048, 0.2f)));
  }

  private String refineTest(String targetTest, String solution, List<String> otherTests, String inst) {
    var prompt = IMPLICIT_IMPORTS + """
        \nRole: QA Engineer.
        Task: Modify the provided JUnit test.
        RULES:
        1. Test the Reference Solution provided.
        2. Ensure the logic is unique and DOES NOT duplicate the 'Other Existing Tests'.
        3. Output ONLY the @Test method.
        """;

    var others = otherTests.stream()
      .filter(t -> !t.equals(targetTest))
      .collect(Collectors.joining("\n---\n"));

    var usr = String.format("Reference Solution:\n%s\n\nOther Existing Tests (DO NOT COPY):\n%s\n\nTest to Modify:\n%s\n\nInstruction:\n%s",
      solution, others, targetTest, inst);

    return extractJava(queryRaw(prompt, usr, 2048, 0.4f))
      .replaceAll("import .*?;", "").trim();
  }

  private String generateNewTest(String signature, String solution, List<String> existingTests, String instruction) {
    var name = extractMethodName(signature);
    var others = String.join("\n---\n", existingTests);

    var prompt = IMPLICIT_IMPORTS + """
        \nRole: QA Engineer.
        Task: Write EXACTLY ONE new JUnit 5 test method for method '%s' based on the user instruction.
        
        INSTRUCTION:
        %s
        
        CRITICAL RULES:
        1. Test the Reference Solution provided below.
        2. CHECK 'Existing Tests' and DO NOT generate a duplicate test case.
        3. Output ONLY the @Test method.
        4. Method signature: public void testName() throws Exception.
        """.formatted(name, instruction);

    var usr = "Reference Solution:\n" + solution + "\n\nExisting Tests (Avoid Duplicates):\n" + others;

    return extractJava(queryRaw(prompt, usr, 1024, 0.5f))
      .replaceAll("import .*?;", "").trim();
  }

  @Override
  public String generateHint(String desc, String sol, String code, String fail, String err) {
    Objects.requireNonNull(desc);
    Objects.requireNonNull(sol);
    Objects.requireNonNull(code);
    Objects.requireNonNull(fail);
    Objects.requireNonNull(err);
    logger.info("generate Hint");
    var usr = """
        CONTEXTE DE L'EXERCICE :
        %s
        SOLUTION DE RÉFÉRENCE (OFFICIELLE) :
        %s
        CODE DE L'ÉTUDIANT (AVEC ERREUR) :
        %s
        TEST QUI ÉCHOUE :
        %s
        MESSAGE D'ERREUR :
        %s
        """.formatted(desc, sol, code, fail, err);

    return cleanFiller(queryRaw(PROMPT_HINT_SYSTEM, usr, 256, 0.7f));
  }

  // --- PRIVATE METHODS FOR GENERATION ---

  private LLMGenerationResultDTO runGenerationTasks(Skeleton skel, int nbTests) throws InterruptedException, ExecutionException {
    try (var scope = Executors.newVirtualThreadPerTaskExecutor()) {
      var fSol = scope.submit(() -> generateSolution(skel));
      var fTest = scope.submit(() -> generateTests(skel, nbTests));
      return new LLMGenerationResultDTO(
        skel.title(), skel.description(), skel.difficulty(), skel.language(),
        skel.functionSignature(), fSol.get(), skel.concepts(), fTest.get()
      );
    }
  }

  private RuntimeException unwrapException(ExecutionException e) {
    logger.error("❌ Erreur critique LLM", e.getCause());
    return new LLMException("Echec de la génération IA", e.getCause());
  }

  private Skeleton generateSkeleton(String prompt) {
    var json = parseJsonSafe(queryRaw(PROMPT_SKELETON, "Subject: " + prompt, 1500, 0.1f));
    return mapJsonToSkeleton(json);
  }

  private Skeleton mapJsonToSkeleton(JsonNode json) {
    var sig = json.path("functionSignature").asText("void todo()").replace(";", "").trim();
    if (!sig.contains("static")) sig = "public static " + sig;
    var concepts = new ArrayList<String>();
    json.path("concepts").forEach(n -> concepts.add(n.asText()));
    return new Skeleton(
      json.path("title").asText("Exercice"), json.path("description").asText(""),
      json.path("difficulty").asText("L1").toUpperCase(), "JAVA", sig, concepts
    );
  }

  private String generateSolution(Skeleton s) {
    var prompt = IMPLICIT_IMPORTS + PROMPT_GEN_SOL;
    return cleanWrapper(extractJava(queryRaw(prompt, "Sig:\n" + s.functionSignature() + "\nDesc:\n" + s.description(), 2048, 0.4f)));
  }

  private List<TestCaseDTO> generateTests(Skeleton s, int nb) {
    var name = extractMethodName(s.functionSignature());
    var prompt = IMPLICIT_IMPORTS + String.format(PROMPT_GEN_TESTS, nb, name, nb, name, name);

    var raw = queryRaw(prompt, "Sig:\n" + s.functionSignature() + "\nDesc:\n" + s.description(), 4096, 0.5f);
    return parseTestCases(cleanWrapper(extractJava(raw)));
  }

  private List<TestCaseDTO> parseTestCases(String code) {
    var tests = new ArrayList<TestCaseDTO>();
    for (var part : code.split("@Test")) {
      if (part.isBlank() || !part.contains("void ")) continue;
      var t = ("@Test\n" + part.trim()).replaceAll("assert\\s+(\\w+)\\s*==\\s*([^:;]+)(?:\\s*:[^;]+)?;", "assertEquals($2, $1);");
      if (t.chars().filter(c -> c == '}').count() < t.chars().filter(c -> c == '{').count()) t += "\n}";
      tests.add(new TestCaseDTO(t, true));
    }
    if (tests.isEmpty()) tests.add(new TestCaseDTO(code, true));
    return tests;
  }

  private void streamRaw(String sys, String usr, Consumer<String> onToken) {
    var p = String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", sys, usr);
    try {
      queryLLMDirect(p, 4096, 0.4f, onToken);
    } catch (Exception e) { throw new LLMException("Erreur stream", e); }
  }

  private String queryRaw(String sys, String usr, int max, float temp) {
    var p = String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", sys, usr);
    try {
      return queryLLMDirect(p, max, temp, null); // <--- null ici
    } catch (Exception e) { throw new LLMException("Erreur query", e); }
  }

  private String queryLLMDirect(String prompt, int max, float temp, Consumer<String> onToken) throws Exception {
    var m = pool.take();
    var fullResponse = new StringBuilder();

    try {
      var params = new InferenceParameters(prompt)
        .setNPredict(max)
        .setTemperature(temp);

      for (var output : m.generate(params)) {
        var text = output.toString();
        if (onToken != null) {
          onToken.accept(text);
        }
        fullResponse.append(text);
      }
      return fullResponse.toString();
    } finally {
      if (!pool.offer(m)) logger.warn("⚠️ Pool overflow");
    }
  }

  private String attemptGeneration(LlamaModel m, String p, int max, float temp, Consumer<String> onToken) {
    var args = new InferenceParameters(p).setTemperature(temp).setNPredict(max).setStopStrings("<|im_end|>");
    for (var i = 0; i < MAX_RETRIES; i++) {
      if (Thread.currentThread().isInterrupted()) throw new LLMException("Interrompu", null);
      var sb = new StringBuilder();
      for (var output : m.generate(args)) {
        var text = output.toString();
        sb.append(text);
        if (onToken != null) onToken.accept(text);
      }
      if (!sb.isEmpty()) return sb.toString().trim();
    }
    throw new LLMException("Réponse vide", null);
  }

  public void streamSkeleton(String userPrompt, Consumer<String> onToken) {
    Objects.requireNonNull(userPrompt);
    Objects.requireNonNull(onToken);
    logger.info("streaming skeleton");
    streamRaw(PROMPT_SKELETON, "Subject: " + userPrompt, onToken);
  }

  public void streamSolution(String jsonSkeletonStr, Consumer<String> onToken) {
    Objects.requireNonNull(jsonSkeletonStr);
    Objects.requireNonNull(onToken);
    logger.info("streaming solution");
    var s = mapJsonToSkeleton(parseJsonSafe(jsonSkeletonStr));
    var prompt = IMPLICIT_IMPORTS + PROMPT_GEN_SOL;
    var usr = "Sig:\n" + s.functionSignature() + "\nDesc:\n" + s.description();
    streamRaw(prompt, usr, onToken);
  }

  public void streamTests(String jsonSkeletonStr, Consumer<String> onToken) {
    Objects.requireNonNull(jsonSkeletonStr);
    Objects.requireNonNull(onToken);
    logger.info("streaming tests");
    var s = mapJsonToSkeleton(parseJsonSafe(jsonSkeletonStr));
    var nb = 3;
    var name = extractMethodName(s.functionSignature());
    var prompt = IMPLICIT_IMPORTS + String.format(PROMPT_GEN_TESTS, nb, name, nb, name, name);
    var usr = "Sig:\n" + s.functionSignature() + "\nDesc:\n" + s.description();
    streamRaw(prompt, usr, onToken);
  }

  public LLMGenerationResultDTO assembleResult(String jsonSkeleton, String solutionCode, String testsCode) {
    Objects.requireNonNull(jsonSkeleton);
    Objects.requireNonNull(solutionCode);
    Objects.requireNonNull(testsCode);
    logger.info("assemble jsonSkeleton + solutionCode + testsCode");
    var skel = mapJsonToSkeleton(parseJsonSafe(jsonSkeleton));
    var cleanSol = cleanWrapper(extractJava(solutionCode));
    var cleanTests = cleanWrapper(extractJava(testsCode));

    var testDTOs = parseTestCases(cleanTests);

    return new LLMGenerationResultDTO(
      skel.title(), skel.description(), skel.difficulty(), skel.language(),
      skel.functionSignature(), cleanSol, skel.concepts(), testDTOs
    );
  }

  // --- Helpers & Parsing ---

  private JsonNode parseJsonSafe(String text) {
    int start = text.indexOf('{'), end = text.lastIndexOf('}');
    if (start == -1 || end == -1) throw new LLMException("JSON introuvable", null);
    try { return mapper.readTree(text.substring(start, end + 1)); }
    catch (Exception e) { return repairAndParse(text.substring(start, end + 1)); }
  }

  private JsonNode repairAndParse(String json) {
    try {
      var fixed = json.replace("{\\\"", "{\"").replace(",\\\"", ",\"").replace("\n", "\\n");
      return mapper.readTree(fixed);
    } catch (Exception e) { throw new LLMException("JSON invalide", e); }
  }

  private String extractJava(String t) {
    if (t == null) return "";
    var m = Pattern.compile("```java(.*?)```", Pattern.DOTALL).matcher(t);
    return m.find() ? m.group(1).trim() : t.replace("```", "").trim();
  }

  private static String extractMethodName(String signature) {
    if (signature == null) return "";
    var matcher = Pattern.compile("(\\w+)\\s*\\(").matcher(signature);
    return matcher.find() ? matcher.group(1) : "";
  }

  private String cleanFiller(String t) {
    return t == null ? "" : t.replaceAll("(?i)^(bien s[uû]r|voici|ok|d'accord).*?[:\\n]\\s*", "").replace("\"", "").trim();
  }

  private String cleanWrapper(String c) {
    if (c != null && c.contains("class ") && c.indexOf('{') < c.lastIndexOf('}')) {
      return c.substring(c.indexOf('{') + 1, c.lastIndexOf('}')).trim();
    }
    return c == null ? "" : c;
  }

  private int extractTestCount(String p) {
    var m = Pattern.compile("(\\d+)\\s*tests?", Pattern.CASE_INSENSITIVE).matcher(p);
    return m.find() ? Math.min(Math.max(Integer.parseInt(m.group(1)), 1), 5) : 3;
  }

  private record Skeleton(String title, String description, String difficulty, String language, String functionSignature, List<String> concepts) {}

  public static class LLMException extends RuntimeException {
    public LLMException(String m, Throwable c) { super(m, c); }
  }

  // --- CONSTANTES PROMPTS ---

  private static final String IMPLICIT_IMPORTS = """
      CONTEXT - EXECUTION ENVIRONMENT:
      The code runs in a class where these imports are ALREADY present.
      DO NOT re-import them. USE THEM DIRECTLY.
      
      // Standard Utils
      import java.util.*;              // List, Map, Set, ArrayList, HashMap...
      import java.util.stream.*;       // Stream, Collectors, IntStream...
      import java.util.function.*;     // Function, Predicate, Supplier...
      import java.util.regex.*;        // Pattern, Matcher
      import java.math.*;              // BigInteger, BigDecimal
      import java.lang.reflect.*;      // Array...
      
      // Static Imports (Use methods without prefix!)
      import static java.lang.Math.*;          // abs, min, max, pow, sqrt...
      import static java.util.Objects.*;       // requireNonNull, checkIndex, isNull...
      import static java.util.Arrays.*;        // asList, sort...
      import static java.util.Collections.*;   // emptyList, reverse, shuffle...
      import static org.junit.jupiter.api.Assertions.*; // assertEquals, assertTrue...
      
      MANDATORY RULES:
      1. NULL CHECK: Use 'requireNonNull(param)' (statically imported). NEVER use 'if (param == null)'.
      2. INTERFACES: Use 'List', 'Map', 'Set' in signatures. NEVER 'ArrayList', 'HashMap'.
      3. OUTPUT: ONLY the Java code block. No text.
      """;

  private static final String PROMPT_SKELETON = """
      You are a Java Architect. Output valid JSON.
      Format: {"title":"...","description":"...","difficulty":"L1","language":"JAVA","functionSignature":"...", "concepts": ["...", "..."]}
      Constraint: Title and Description in FRENCH.
      
      DIFFICULTY RULES:
      - L1: Beginner (Loops)
      - L2: Intermediate (Lists)
      - L3: Advanced (Streams)
      - M1: Expert (Algorithmic)
      - M2: Master (Concurrency)
      
      CODE CONSTRAINTS:
      1. functionSignature: single STATIC method signature (e.g. "public static int sum(int[] t)").
      2. NO class wrapper.
      3. INTERFACE ONLY: Use 'List', 'Map', 'Set' for parameters. NEVER use 'ArrayList', 'HashMap', 'HashSet'.
      """;

  private static final String PROMPT_GEN_SOL = """
      \nWrite Java implementation. Markdown java. NO TODOs.
      OUTPUT ONLY THE METHOD. NO CLASS WRAPPER. MUST be STATIC.
      STRICTLY USE: 'requireNonNull(param)' for validation.
      DO NOT USE: 'if (param == null)'.
      """;

  private static final String PROMPT_GEN_TESTS = """
      \nRole: QA Engineer.
      Task: Write %d distinct JUnit 5 test methods for method '%s'.
      
      CRITICAL OUTPUT RULES:
      1. DO NOT GENERATE A CLASS. Output ONLY the @Test methods directly.
      2. Generate exactly %d separate methods.
      3. Call the method DIRECTLY (e.g. '%s(...)'), DO NOT use a class prefix like 'Solution.%s'.
      4. Method signature MUST be: public void testName() throws Exception.
      5. Use assertEquals(expected, actual).
      """;

  private static final String PROMPT_HINT_SYSTEM = """
      Tu es un assistant pédagogique expert en Java.
      Ta mission est d'aider un étudiant bloqué en lui donnant un INDICE SUBTIL.
      
      RÈGLES STRICTES :
      1. Compare le code de l'étudiant avec la solution de référence (cachée).
      2. Identifie la logique manquante ou l'erreur conceptuelle.
      3. Donne un indice court (1 phrase max) en FRANÇAIS.
      4. NE DONNE JAMAIS LA RÉPONSE DIRECTEMENT ni de code.
      5. Sois encourageant mais précis.
      """;

  private static final String PROMPT_REFINE_SOL = """
      \nRole: Senior Java Developer.
      Task: Modify code based on instruction.
      Constraint: FULL CODE ONLY. NO CLASS WRAPPER. STATIC METHOD.
      """;
}