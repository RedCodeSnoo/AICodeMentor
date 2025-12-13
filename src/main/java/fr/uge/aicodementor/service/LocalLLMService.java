package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.InferenceParameters;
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
  private static final int POOL_SIZE = 2;
  private static final int MAX_RETRIES = 3;
  private static final int GLOBAL_TIMEOUT_SECONDS = 90;
  private final ExecutorService timeoutExecutor = Executors.newVirtualThreadPerTaskExecutor();

  @Inject
  @ConfigProperty(name = "llm.model.path", defaultValue = "./models/qwen.gguf")
  private String modelPath;

  private final BlockingQueue<LlamaModel> modelPool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> allModels = new ArrayList<>();
  private final ReentrantLock destroyLock = new ReentrantLock();

  private final ObjectMapper objectMapper = new ObjectMapper();

  private static final String IMPLICIT_IMPORTS_CONTEXT = """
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

  @PostConstruct
  public void init() {
    LOGGER.info("🔥 [LLM] Initialisation du pool (" + POOL_SIZE + " instances) avec : " + modelPath);
    var gpuParams = new ModelParameters()
      .setModel(modelPath)
      .setGpuLayers(999);

    LlamaModel.setLogger(LogFormat.TEXT, (level, message) -> {
      if (level.name().equals("ERROR") || level.name().equals("WARN")) {
        LOGGER.warning("LLAMA_LOG [" + level + "]: " + message.trim());
      }
    });

    for (int i = 0; i < POOL_SIZE; i++) {
      try {
        var model = new LlamaModel(gpuParams);
        modelPool.add(model);
        allModels.add(model);
        LOGGER.info("✅ Instance " + (i + 1) + " chargée sur le GPU.");
      } catch (Exception e) {
        LOGGER.warning("⚠️ Échec GPU pour instance " + (i + 1) + ". Repli CPU.");
        try {
          var cpuParams = new ModelParameters()
            .setModel(modelPath)
            .setGpuLayers(0);
          var cpuModel = new LlamaModel(cpuParams);
          modelPool.add(cpuModel);
          allModels.add(cpuModel);
        } catch (Exception ex) {
          throw new IllegalStateException("❌ Erreur critique : Impossible de charger le modèle.", ex);
        }
      }
    }
  }

  @PreDestroy
  public void destroy() {
    destroyLock.lock();
    try {
      if (allModels.isEmpty()) return;
      LOGGER.info("🛑 Arrêt du service LLM...");
      for (var model : allModels) {
        try {
          model.close();
        } catch (Exception e) {
          LOGGER.warning("Erreur lors de la fermeture du modèle : " + e.getMessage());
        }
      }
      allModels.clear();
      modelPool.clear();
    } finally {
      destroyLock.unlock();
    }
  }

  @Override
  public LLMGenerationResultDTO generateExercise(String userPrompt) {
    Objects.requireNonNull(userPrompt);
    try {
      var nbTests = extractDesiredTestCount(userPrompt);
      LOGGER.info("⚡ Étape 0 : Configuration (" + nbTests + " tests).");
      LOGGER.info("⚡ Étape 1 : Squelette...");
      var skeleton = generateSkeleton(userPrompt);
      LOGGER.info("   -> Titre : " + skeleton.title() + " | Diff : " + skeleton.difficulty());

      try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        LOGGER.info("⚡ Étape 2 : Solution & Tests (Parallèle)...");
        var futureSolution = executor.submit(() -> generateSolution(skeleton));
        var futureTests = executor.submit(() -> generateTests(skeleton, nbTests));

        var solutionCode = futureSolution.get();
        var testCases = futureTests.get();

        LOGGER.info("🎉 Génération réussie !");
        return new LLMGenerationResultDTO(
          skeleton.title(), skeleton.description(), skeleton.difficulty(),
          skeleton.language(), skeleton.functionSignature(),
          solutionCode, skeleton.concepts(),
          testCases
        );
      }
    } catch (Exception e) {
      LOGGER.log(Level.SEVERE, "❌ Erreur Génération", e);
      throw new RuntimeException("Erreur : " + e.getMessage());
    }
  }

  @Override
  public String generateHint(String description, String solutionCode, String studentCode, String failingTest, String error) {
    Objects.requireNonNull(description); Objects.requireNonNull(solutionCode); Objects.requireNonNull(studentCode); Objects.requireNonNull(failingTest); Objects.requireNonNull(error);

    var systemPrompt = """
              Tu es un assistant pédagogique expert en Java.
              Ta mission est d'aider un étudiant bloqué en lui donnant un INDICE SUBTIL.
              
              RÈGLES STRICTES :
              1. Compare le code de l'étudiant avec la solution de référence (cachée).
              2. Identifie la logique manquante ou l'erreur conceptuelle.
              3. Donne un indice court (1 phrase max) en FRANÇAIS.
              4. NE DONNE JAMAIS LA RÉPONSE DIRECTEMENT ni de code.
              5. Sois encourageant mais précis.
              """;

    var userPrompt = String.format("""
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
      """, description, solutionCode, studentCode, failingTest, error);

    return cleanConversationalFiller(queryRawText(systemPrompt, userPrompt, 256, 0.7f));
  }

  @Override
  public String refineTitle(String current, String instruction) {
    Objects.requireNonNull(current); Objects.requireNonNull(instruction);
    return cleanConversationalFiller(queryRawText("Rename exercise in French. Max 10 words. OUTPUT ONLY TITLE.",
      "Title: " + current + "\nInstruction: " + instruction, 128, 0.7f));
  }

  @Override
  public String refineDescription(String current, String instruction) {
    Objects.requireNonNull(current); Objects.requireNonNull(instruction);
    return cleanConversationalFiller(queryRawText("Rewrite text in French. Output ONLY new text.",
      "Original:\n" + current + "\nInstruction:\n" + instruction, 1024, 0.7f));
  }

  @Override
  public String refineSignature(String current, String instruction) {
    Objects.requireNonNull(current); Objects.requireNonNull(instruction);
    var res = queryRawText("Modify Java signature. Output ONLY signature. MUST be STATIC. Use INTERFACES (Map, List) not concrete types.",
      "Sig: " + current + "\nInst: " + instruction, 256, 0.2f);
    return cleanConversationalFiller(res).replace(";", "").trim();
  }

  @Override
  public String refineSolution(String currentCode, String signature, String instruction) {
    Objects.requireNonNull(currentCode); Objects.requireNonNull(signature); Objects.requireNonNull(instruction);

    var prompt = IMPLICIT_IMPORTS_CONTEXT + """
      \nRole: Senior Java Developer.
      Task: Modify code based on instruction.
      Constraint: FULL CODE ONLY. NO CLASS WRAPPER. STATIC METHOD.
      """;

    var userPrompt = String.format("Sig:\n%s\nCode:\n%s\nInst:\n%s", signature, currentCode, instruction);
    var raw = queryRawText(prompt, userPrompt, 2048, 0.2f);
    return cleanClassWrapper(extractJavaCode(raw));
  }

  @Override
  public String refineTest(String currentTest, String context, String signature, String description, String instruction) {
    Objects.requireNonNull(currentTest); Objects.requireNonNull(context);
    var raw = queryRawText(IMPLICIT_IMPORTS_CONTEXT + "\nModify JUnit test. Output ONLY @Test method.",
      "Test:\n" + currentTest + "\nInst:\n" + instruction, 2048, 0.4f);
    return extractJavaCode(raw).replaceAll("import .*?;", "").trim();
  }

  private Skeleton generateSkeleton(String prompt) {
    var system = """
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

    var raw = queryRawText(system, "Subject: " + prompt, 1500, 0.1f);
    var json = parseJsonSafe(raw);

    var signature = "public static void todo()";
    if (json.has("functionSignature")) {
      var s = json.get("functionSignature").asText();
      if (!s.contains("class")) signature = s.replace(";", "").trim();
    }

    var concepts = new ArrayList<String>();
    if (json.has("concepts") && json.get("concepts").isArray()) {
      json.get("concepts").forEach(n -> concepts.add(n.asText()));
    }

    var difficulty = json.has("difficulty") ? json.get("difficulty").asText().toUpperCase() : "L1";
    if (!List.of("L1", "L2", "L3", "M1", "M2").contains(difficulty)) difficulty = "L1";

    return new Skeleton(
      json.path("title").asText("Exercice"),
      json.path("description").asText(""),
      difficulty,
      "JAVA",
      signature,
      concepts
    );
  }

  private String generateSolution(Skeleton skel) {
    var prompt = IMPLICIT_IMPORTS_CONTEXT + """
      \nWrite Java implementation. Markdown java. NO TODOs.
      OUTPUT ONLY THE METHOD. NO CLASS WRAPPER. MUST be STATIC.
      STRICTLY USE: 'requireNonNull(param)' for validation.
      DO NOT USE: 'if (param == null)'.
      """;

    var raw = queryRawText(prompt, "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), 2048, 0.4f);
    return cleanClassWrapper(extractJavaCode(raw));
  }

  private List<TestCaseDTO> generateTests(Skeleton skel, int nbTests) {
    LOGGER.info("   -> Thread Tests (" + nbTests + ")");
    var methodName = extractMethodName(skel.functionSignature());
    var prompt = IMPLICIT_IMPORTS_CONTEXT + String.format("""
      \nRole: QA Engineer.
      Task: Write %d distinct JUnit 5 test methods for method '%s'.
      
      CRITICAL OUTPUT RULES:
      1. DO NOT GENERATE A CLASS. Output ONLY the @Test methods directly.
      2. Generate exactly %d separate methods.
      3. Call the method DIRECTLY (e.g. '%s(...)'), DO NOT use a class prefix like 'Solution.%s'.
      4. Method signature MUST be: public void testName() throws Exception.
      5. Use assertEquals(expected, actual).
      """, nbTests, methodName, nbTests, methodName, methodName);
    var raw = queryRawText(prompt, "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), 4096, 0.5f);
    var code = cleanClassWrapper(extractJavaCode(raw));

    var tests = new ArrayList<TestCaseDTO>();
    var parts = code.split("@Test");
    for (var part : parts) {
      if (part.trim().isEmpty()) continue;
      if (!part.contains("void ")) continue;
      var finalCode = "@Test\n" + part.trim();
      finalCode = finalCode.replaceAll("assert\\s+(\\w+)\\s*==\\s*([^:;]+)(?:\\s*:[^;]+)?;", "assertEquals($2, $1);");
      long open = finalCode.chars().filter(ch -> ch == '{').count();
      long close = finalCode.chars().filter(ch -> ch == '}').count();
      if (close < open) {
        finalCode += "\n}";
      }
      tests.add(new TestCaseDTO(finalCode, true));
    }
    if (tests.isEmpty()) {
      tests.add(new TestCaseDTO(code, true));
    }
    return tests;
  }

  private String queryRawText(String sys, String usr, int max, float temp) {
    try {
      return queryLLMDirect(String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", sys, usr), max, temp);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private String queryLLMDirect(String fullPrompt, int maxTokens, float temp) throws Exception {
    Callable<String> generationTask = () -> {
      LlamaModel model = null;
      try {
        model = modelPool.take();
        var params = new InferenceParameters(fullPrompt)
          .setTemperature(temp)
          .setNPredict(maxTokens)
          .setRepeatPenalty(1.1f)
          .setStopStrings("<|im_end|>");
        for (var attempt = 1; attempt <= MAX_RETRIES; attempt++) {
          var sb = new StringBuilder();
          for (var output : model.generate(params)) {
            if (Thread.currentThread().isInterrupted()) {
              LOGGER.warning("🚫 Génération interrompue par le client.");
              throw new InterruptedException("Génération annulée");
            }
            sb.append(output.toString());
          }
          var res = sb.toString().trim();
          if (!res.isBlank()) return res;
          LOGGER.warning("⚠️ Réponse vide du LLM (Tentative " + attempt + "/" + MAX_RETRIES + ")");
        }
        throw new RuntimeException("Échec génération après " + MAX_RETRIES + " tentatives (Réponses vides).");
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw e;
      } finally {
        if (model != null) {
          boolean success = modelPool.offer(model);
          if (!success) LOGGER.warning("⚠️ Pool plein, impossible de rendre le modèle !");
        }
      }
    };
    Future<String> future = timeoutExecutor.submit(generationTask);

    try {
      return future.get(GLOBAL_TIMEOUT_SECONDS, TimeUnit.SECONDS);

    } catch (TimeoutException e) {
      future.cancel(true); // On envoie le signal d'interruption au thread de génération
      LOGGER.severe("⏱️ TIMEOUT : L'IA a mis plus de " + GLOBAL_TIMEOUT_SECONDS + "s.");
      throw new RuntimeException("Le délai de génération est dépassé (" + GLOBAL_TIMEOUT_SECONDS + "s).");

    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RuntimeException("Service interrompu.");
    } catch (ExecutionException e) {
      throw new RuntimeException(e.getCause().getMessage());
    }
  }


  private String extractJavaCode(String text) {
    var m = Pattern.compile("```java(.*?)```", Pattern.DOTALL).matcher(text);
    return m.find() ? m.group(1).trim() : text.replace("```", "").trim();
  }

  private String extractMethodName(String signature) {
    if (signature == null) return "";
    var matcher = Pattern.compile("(\\w+)\\s*\\(").matcher(signature);
    if (matcher.find()) {
      return matcher.group(1);
    }
    return "";
  }

  private String cleanConversationalFiller(String text) {
    if (text == null) return "";
    return text.replaceAll("(?i)^(bien s[uû]r|voici|ok|d'accord).*?[:\\n]\\s*", "").replace("\"", "").trim();
  }

  private int extractDesiredTestCount(String prompt) {
    var m = Pattern.compile("(\\d+)\\s*tests?", Pattern.CASE_INSENSITIVE).matcher(prompt);
    return m.find() ? Math.max(1, Math.min(Integer.parseInt(m.group(1)), 5)) : 3;
  }

  private String cleanClassWrapper(String code) {
    if (code == null) return "";
    if (code.contains("class ") && code.contains("{") && code.contains("}")) {
      int start = code.indexOf('{');
      int end = code.lastIndexOf('}');
      if (start != -1 && end != -1 && start < end) {
        var inside = code.substring(start + 1, end).trim();
        if (!inside.isEmpty()) return inside;
      }
    }
    return code;
  }

  private JsonNode parseJsonSafe(String text) {
    var start = text.indexOf('{');
    var end = text.lastIndexOf('}');
    if (start == -1 || end == -1) {
      LOGGER.severe("❌ JSON introuvable :\n" + text);
      throw new RuntimeException("Pas de JSON trouvé");
    }
    var jsonString = text.substring(start, end + 1);
    jsonString = jsonString.replaceAll("\"\\s*\\+\\s*\"", "");
    try {
      return objectMapper.readTree(jsonString);
    } catch (Exception e) {
      LOGGER.warning("⚠️ JSON malformé (" + e.getMessage() + "). Tentative de réparation...");
      try {
        var fixed = jsonString
          .replace("{\\\"", "{\"")
          .replace(",\\\"", ",\"")
          .replace(", \\\"", ",\"")
          .replace("\n", "\\n")
          .replace("\r", "");
        return objectMapper.readTree(fixed);
      } catch (Exception ex2) {
        LOGGER.severe("❌ Échec total parsing JSON après réparation.");
        throw new RuntimeException(ex2);
      }
    }
  }

  private record Skeleton(String title, String description, String difficulty, String language, String functionSignature, List<String> concepts) {}
}