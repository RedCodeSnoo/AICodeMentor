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
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

@ApplicationScoped
@SuppressWarnings("unused")
public class LocalLLMService implements LLMService {

  private static final Logger LOGGER = Logger.getLogger(LocalLLMService.class.getName());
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
    LOGGER.info("🔥 [LLM] Init pool (" + POOL_SIZE + ") : " + modelPath);
    LlamaModel.setLogger(LogFormat.TEXT, (lvl, msg) -> {
      if ("ERROR".equals(lvl.name()) || "WARN".equals(lvl.name())) LOGGER.warning("LLAMA: " + msg.trim());
    });
    for (int i = 0; i < POOL_SIZE; i++) createAndAddModel(i);
  }

  private void createAndAddModel(int index) {
    try {
      var m = new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(999));
      pool.add(m);
      allModels.add(m);
      LOGGER.info("✅ Instance " + (index + 1) + " (GPU).");
    } catch (Exception e) {
      LOGGER.warning("⚠️ CPU fallback pour instance " + (index + 1));
      pool.add(new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(0)));
      allModels.add(pool.peek());
    }
  }

  @PreDestroy
  public void destroy() {
    lock.lock();
    try {
      if (allModels.isEmpty()) return;
      LOGGER.info("🛑 Arrêt LLM...");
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
    LOGGER.info("⚡ Génération : " + skel.title() + " (" + nbTests + " tests)");

    try {
      return runGenerationTasks(skel, nbTests);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new LLMException("Génération interrompue", e);
    } catch (ExecutionException e) {
      throw unwrapException(e);
    }
  }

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
    LOGGER.log(Level.SEVERE, "❌ Erreur critique LLM", e.getCause());
    return new LLMException("Echec de la génération IA", e.getCause());
  }

  @Override
  public String generateHint(String desc, String sol, String code, String fail, String err) {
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

  @Override
  public String refineTitle(String cur, String inst) {
    return cleanFiller(queryRaw("Rename exercise in French. Max 10 words. OUTPUT ONLY TITLE.",
      "Title: " + cur + "\nInstruction: " + inst, 128, 0.7f));
  }

  @Override
  public String refineDescription(String cur, String inst) {
    return cleanFiller(queryRaw("Rewrite text in French. Output ONLY new text.",
      "Original:\n" + cur + "\nInstruction:\n" + inst, 1024, 0.7f));
  }

  @Override
  public String refineSignature(String cur, String inst) {
    var res = queryRaw("Modify Java signature. Output ONLY signature. MUST be STATIC. Use INTERFACES (Map, List) not concrete types.",
      "Sig: " + cur + "\nInst: " + inst, 256, 0.2f);
    return cleanFiller(res).replace(";", "").trim();
  }

  @Override
  public String refineSolution(String code, String sig, String inst) {
    var usr = String.format("Sig:\n%s\nCode:\n%s\nInst:\n%s", sig, code, inst);
    return cleanWrapper(extractJava(queryRaw(IMPLICIT_IMPORTS + PROMPT_REFINE_SOL, usr, 2048, 0.2f)));
  }

  @Override
  public String refineTest(String test, String ctx, String sig, String desc, String inst) {
    var prompt = IMPLICIT_IMPORTS + "\nModify JUnit test. Output ONLY @Test method.";
    return extractJava(queryRaw(prompt, "Test:\n" + test + "\nInst:\n" + inst, 2048, 0.4f))
      .replaceAll("import .*?;", "").trim();
  }

  private Skeleton generateSkeleton(String prompt) {
    var json = parseJsonSafe(queryRaw(PROMPT_SKELETON, "Subject: " + prompt, 1500, 0.1f));
    return mapJsonToSkeleton(json);
  }

  private Skeleton mapJsonToSkeleton(JsonNode json) {
    var sig = json.path("functionSignature").asText("void todo()").replace(";", "").trim();
    if (!sig.contains("static")) sig = "public static " + sig; // Safety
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

  private String queryRaw(String sys, String usr, int max, float temp) {
    var p = String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", sys, usr);
    try {
      return queryLLMDirect(p, max, temp);
    } catch (Exception e) { throw new LLMException("Erreur query", e); }
  }

  private String queryLLMDirect(String prompt, int max, float temp) throws Exception {
    var future = executor.submit(() -> {
      LlamaModel m = pool.take();
      try { return attemptGeneration(m, prompt, max, temp); }
      finally { if (!pool.offer(m)) LOGGER.warning("⚠️ Pool overflow"); }
    });
    try { return future.get(TIMEOUT, TimeUnit.SECONDS); }
    catch (TimeoutException e) { future.cancel(true); throw new LLMException("Timeout", e); }
  }

  private String attemptGeneration(LlamaModel m, String p, int max, float temp) {
    var args = new InferenceParameters(p).setTemperature(temp).setNPredict(max).setStopStrings("<|im_end|>");
    for (int i = 0; i < MAX_RETRIES; i++) {
      if (Thread.currentThread().isInterrupted()) throw new LLMException("Interrompu", null);
      var sb = new StringBuilder();
      m.generate(args).forEach(sb::append);
      if (!sb.isEmpty()) return sb.toString().trim();
    }
    throw new LLMException("Réponse vide", null);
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

    public LLMException(String m, Throwable c) {
      super(m, c);
    }
  }

  // --- CONSTANTES PROMPTS (IDENTIQUES À TON FICHIER ORIGINAL) ---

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