package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaOutput;
import de.kherud.llama.args.LogFormat;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
@SuppressWarnings("unused")
public class LocalLLMService implements LLMService {


  private static final Logger LOGGER = Logger.getLogger(LocalLLMService.class.getName());
  private static final int POOL_SIZE = 2;
  private static final int MAX_RETRIES = 3;
  private static final String MODEL_PATH = "./models/qwen.gguf";

  private final BlockingQueue<LlamaModel> modelPool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> allModels = new ArrayList<>();
  private final ReentrantLock destroyLock = new ReentrantLock();

  private final ObjectMapper objectMapper = new ObjectMapper();


  @PostConstruct
  public void init() {
    LOGGER.info("🔥 [LLM] Initialisation du pool (" + POOL_SIZE + " instances)...");
    ModelParameters gpuParams = new ModelParameters()
      .setModel(MODEL_PATH)
      .setGpuLayers(999);
    LlamaModel.setLogger(LogFormat.TEXT, (level, message) -> {
      if (level.name().equals("ERROR") || level.name().equals("WARN")) {
        LOGGER.warning("LLAMA_LOG [" + level + "]: " + message.trim());
      }
    });
    for (int i = 0; i < POOL_SIZE; i++) {
      try {
        LlamaModel model = new LlamaModel(gpuParams);
        modelPool.add(model);
        allModels.add(model);
        LOGGER.info("✅ Instance " + (i + 1) + " chargée sur le GPU.");
      } catch (Exception e) {
        LOGGER.warning("⚠️ Échec GPU pour instance " + (i + 1) + ". Repli CPU.");
        try {
          ModelParameters cpuParams = new ModelParameters()
            .setModel(MODEL_PATH)
            .setGpuLayers(0);
          LlamaModel cpuModel = new LlamaModel(cpuParams);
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
      for (LlamaModel model : allModels) {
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
    try {
      int nbTests = extractDesiredTestCount(userPrompt);
      LOGGER.info("⚡ Étape 0 : Configuration (" + nbTests + " tests).");
      LOGGER.info("⚡ Étape 1 : Squelette...");
      Skeleton skeleton = generateSkeleton(userPrompt);
      LOGGER.info("   -> Titre : " + skeleton.title());
      try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
        LOGGER.info("⚡ Étape 2 : Solution & Tests (Parallèle)...");
        var futureSolution = executor.submit(() -> generateSolution(skeleton));
        var futureTests = executor.submit(() -> generateTests(skeleton, nbTests));
        String solutionCode = futureSolution.get();
        List<TestCaseDTO> testCases = futureTests.get();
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


    for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
      try {
        System.out.println("[LLM] Tentative " + attempt + "/" + MAX_RETRIES);
        lastResponse = callModel(currentPrompt);

        System.out.println("==================== TENTATIVE LLM ====================");
        System.out.println(lastResponse);
        System.out.println("=======================================================");

        return parseJSON(lastResponse);
      } catch (Exception e) {
        System.err.println("[LLM] Erreur tentative " + attempt + ": " + e.getMessage());
        currentPrompt = buildRetryPrompt(lastResponse, e.getMessage());
      }
    }
//    return parseJSON(lastResponse);
    throw new RuntimeException("Impossible de générer un JSON valide après " + MAX_RETRIES + " tentatives");
  }

  @Override
  public String generateHint(String description, String studentCode, String failingTest, String error) {
    String systemPrompt = """
              Tu es un tuteur pédagogique expert en Java.
              Un étudiant a échoué à un test spécifique sur un exercice.
              
              TES RÈGLES :
              1. Analyse pourquoi le code de l'étudiant échoue POUR CE TEST PRÉCIS.
              2. Utilise le message d'erreur et le code du test pour comprendre le décalage.
              3. Donne un INDICE COURT (1 ou 2 phrases) pour débloquer l'étudiant sur ce cas précis.
              4. NE DONNE PAS LA SOLUTION. Ne donne pas de code corrigé.
              5. Sois pédagogique : explique le concept mal compris ou le cas limite oublié (ex: "As-tu pensé aux nombres négatifs ?").
              """;

    // On construit un prompt riche avec tout le contexte
    String userPrompt = String.format(
      "CONSIGNE :\n%s\n\nCODE ÉTUDIANT :\n%s\n\nTEST QUI ÉCHOUE :\n%s\n\nMESSAGE D'ERREUR :\n%s",
      description, studentCode, failingTest, error
    );

    String fullPrompt = String.format(
      "<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n",
      systemPrompt, userPrompt
    );

    System.out.println("========= SOUMISSION POUR TEST =========");
    System.out.println(fullPrompt);
    System.out.println("========================================");

    var inferParams = new InferenceParameters(fullPrompt)
      .setTemperature(0.7f)
      .setStopStrings("<|im_end|>", "<|endoftext|>");

    StringBuilder sb = new StringBuilder();
    for (LlamaOutput output : model.generate(inferParams)) {
      sb.append(output.toString());
    }
    return sb.toString().trim();
  }


  private String callModel(String userPrompt) {
    String systemPrompt = """
                Tu es un générateur d'exercices Java.
                Réponds UNIQUEMENT avec un JSON valide sur UNE SEULE LIGNE.
                Format requis:
                {"title":"...","description":"...","difficulty":"EASY|MEDIUM|HARD","language":"JAVA",
                "functionSignature":"...","solutionCode":"...","testCases":[{"junitCode":"@Test void test()...","visible":true}]}
                Génère des tests unitaires JUnit 5 complets dans le champ junitCode.
                Ne fais jamais de classe mais uniquement une methode
                """;

    String fullPrompt = String.format(
      "<|system|>%n%s<|end|>%n<|user|>%n%s<|end|>%n<|assistant|>%n",
      systemPrompt, userPrompt
    );

    var inferParams = new InferenceParameters(fullPrompt)
      .setTemperature(0.5f)
      .setStopStrings("<|end|>", "<|endoftext|>");

    StringBuilder sb = new StringBuilder();
    for (LlamaOutput output : model.generate(inferParams)) {
      sb.append(output.toString());

  // --- RAFFINEMENTS ---

  @Override
  public String refineTitle(String current, String instruction) {
    return cleanConversationalFiller(queryRawText("""
      You are a Pedagogical Editor. Task: Rename the exercise.
      Format: Plain text (French). Max 10 words. Constraint: OUTPUT ONLY THE TITLE.
      """, "Titre actuel: " + current + "\nInstruction: " + instruction + "\nNouveau titre :", 128, 0.7f));
  }

  @Override
  public String refineDescription(String current, String instruction) {
    return cleanConversationalFiller(queryRawText("""
      You are a Text Editor. Task: Rewrite the text.
      Output: The new text ONLY. Constraint: NO conversational filler.
      """, "ORIGINAL:\n" + current + "\nINSTRUCTION:\n" + instruction + "\nMODIFIÉ :", 1024, 0.7f));
  }

  @Override
  public String refineSignature(String current, String instruction) {
    String res = queryRawText("""
      You are a Java Architect. Task: Modify the method signature.
      Constraint: Output ONLY the method signature (no class, no body).
      Constraint: Ensure the method is STATIC (e.g. public static int add(int a, int b)).
      """, "Signature: " + current + "\nInstruction: " + instruction + "\nNew Signature :", 256, 0.2f);
    return cleanConversationalFiller(res).replace(";", "").trim();
  }

  @Override
  public String refineSolution(String currentCode, String signature, String instruction) {
    return extractJavaCode(queryRawText("""
      You are a Senior Java Expert. Task: Modify code.
      Format: Markdown block (```java).
      Constraint: FULL CODE ONLY.
      Constraint: OUTPUT ONLY THE METHOD. NO CLASS WRAPPER.
      """, "Signature:\n" + signature + "\nCode:\n" + currentCode + "\nInstruction:\n" + instruction, 2048, 0.2f));
  }

  @Override
  public String refineTest(String currentTest, String context, String signature, String description, String instruction) {
    String raw = queryRawText("""
      You are a JUnit 5 Expert. Task: Modify unit test.
      Format: Markdown block (```java). Constraint: @Test method only.
      """, "Context:\n" + description + "\nTest:\n" + currentTest + "\nInstruction:\n" + instruction, 2048, 0.4f);
    String code = extractJavaCode(raw);
    return code.contains("import") ? code : "import org.junit.jupiter.api.Test;\nimport static org.junit.jupiter.api.Assertions.*;\n\n" + code;
  }

  // --- Generation ---

  private Skeleton generateSkeleton(String prompt) {
    String system = """
      You are a Java Architect. Output valid JSON.
      Format: {"title":"...","description":"...","difficulty":"EASY","language":"JAVA","functionSignature":"...", "concepts": ["...", "..."]}
      Constraint: Title and Description in FRENCH. concepts is a list of strings.
      
      CRITICAL CODE CONSTRAINTS:
      1. functionSignature MUST be a single STATIC METHOD SIGNATURE (e.g. "public static int sum(int[] arr)").
      2. DO NOT generate a class wrapper.
      3. DO NOT include method body in signature (use "throws Exception" if needed, but no {}).

      CRITICAL JSON CONSTRAINTS:
      1. Do NOT use real line breaks inside strings. Use \\n.
      2. ESCAPE all double quotes inside code strings (e.g. "msg" -> \\"msg\\").
      3. Output MUST be a single valid JSON object.
      """;
    String raw = queryRawText(system, "Subject: " + prompt, 1500, 0.1f);
    JsonNode json = parseJsonSafe(raw);
    String signature = "public static void todo()";
    if (json.has("functionSignature")) {
      JsonNode node = json.get("functionSignature");
      String rawSig = (node.isArray() && !node.isEmpty()) ? node.get(0).asText() : node.asText();
      if (!rawSig.contains("class")) {
        signature = rawSig.replace(";", "").trim();
      }
    }
    List<String> concepts = new ArrayList<>();
    if (json.has("concepts") && json.get("concepts").isArray()) {
      json.get("concepts").forEach(n -> concepts.add(n.asText()));
    }
    return new Skeleton(
      json.path("title").asText("Exercice"),
      json.path("description").asText(""),
      "EASY", "JAVA", signature, concepts
    );
  }

  private String buildRetryPrompt(String lastResponse, String error) {
    String snippet = (lastResponse != null && lastResponse.length() > 300)
      ? lastResponse.substring(0, 300)
      : (lastResponse != null ? lastResponse : "");
    return "Erreur: " + error + "\nRéponse invalide: " + snippet + "\nRefais un JSON complet et valide sur une seule ligne avec le champ junitCode.";

  private String generateSolution(Skeleton skel) {
    LOGGER.info("   -> Thread Solution");
    return extractJavaCode(queryRawText("""
      Senior Java Expert. Write implementation. Markdown java.
      Constraint: NO TODOs. FULL CODE.
      Constraint: OUTPUT ONLY THE METHOD. NO CLASS WRAPPER.
      Constraint: The method MUST be STATIC.
      """, "Signature:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), 2048, 0.4f));
  }

  private List<TestCaseDTO> generateTests(Skeleton skel, int nbTests) {
    LOGGER.info("   -> Thread Tests (" + nbTests + ")");
    String raw = queryRawText(String.format(
        "QA Expert. Write %d JUnit 5 tests. Markdown java. " +
          "Constraint: The method to test is STATIC and located in a class named 'Solution'. Call it like 'Solution.myMethod()'. " +
          "Constraint: NO CLASS WRAPPER around your tests. Just the @Test methods.", nbTests),
      "Signature:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), nbTests > 2 ? 4096 : 2048, 0.5f);
    String fullCode = extractJavaCode(raw);
    List<TestCaseDTO> tests = new ArrayList<>();
    String[] parts = fullCode.split("@Test");
    for (int i = 1; i < parts.length; i++) {
      String part = parts[i].trim();
      int openIndex = part.indexOf('{');
      if (openIndex != -1) {
        int closeIndex = findMatchingCloseBrace(part, openIndex);
        if (closeIndex != -1) {
          String methodBody = part.substring(0, closeIndex + 1);
          String finalCode = "import org.junit.jupiter.api.Test;\nimport static org.junit.jupiter.api.Assertions.*;\n\n@Test\n" + methodBody;
          tests.add(new TestCaseDTO(finalCode, true));
        }
      }
    }
    if (tests.isEmpty()) {
      tests.add(new TestCaseDTO("import org.junit.jupiter.api.Test;\nimport static org.junit.jupiter.api.Assertions.*;\n\n" + fullCode, true));
    }
    return tests;
  }

  // --- OUTILS TECHNIQUES ---

  private String cleanConversationalFiller(String text) {
    if (text == null) return "";
    return text.replaceAll("(?i)^(bien s[uû]r|voici|ok|d'accord).*?[:\\n]\\s*", "").replace("\"", "").trim();
  }

  private int extractDesiredTestCount(String prompt) {
    Matcher m = Pattern.compile("(\\d+)\\s*tests?", Pattern.CASE_INSENSITIVE).matcher(prompt);
    return m.find() ? Math.max(1, Math.min(Integer.parseInt(m.group(1)), 5)) : 3;
  }

  private String queryRawText(String system, String user, int maxTokens, float temp) {
    try {
      return queryLLMDirect(String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", system, user), maxTokens, temp);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  private String queryLLMDirect(String fullPrompt, int maxTokens, float temp) throws Exception {
    LlamaModel model = null;
    try {
      model = modelPool.take();
      var params = new InferenceParameters(fullPrompt)
        .setTemperature(temp)
        .setNPredict(maxTokens)
        .setRepeatPenalty(1.1f)
        .setStopStrings("<|im_end|>");
      for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
        StringBuilder sb = new StringBuilder();
        for (LlamaOutput output : model.generate(params)) {
          if (Thread.currentThread().isInterrupted()) {
            LOGGER.warning("🚫 Génération interrompue par le client.");
            throw new InterruptedException("Génération annulée");
          }
          sb.append(output.toString());
        }
        String res = sb.toString().trim();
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
  }

  private String extractJavaCode(String text) {
    Matcher m = Pattern.compile("```java(.*?)```", Pattern.DOTALL).matcher(text);
    return m.find() ? m.group(1).trim() : text.replace("```", "").trim();
  }

  private JsonNode parseJsonSafe(String text) {
    int start = text.indexOf('{');
    int end = text.lastIndexOf('}');
    if (start == -1 || end == -1) {
      LOGGER.severe("❌ JSON introuvable :\n" + text);
      throw new RuntimeException("Pas de JSON trouvé");
    }
    String jsonString = text.substring(start, end + 1);
    jsonString = jsonString.replaceAll("\"\\s*\\+\\s*\"", "");
    try {
      return objectMapper.readTree(jsonString);
    } catch (Exception e) {
      LOGGER.warning("⚠️ JSON malformé. Tentative de réparation...");
      String temp = jsonString.replace("\n", "\\n").replace("\r", "");
      try {
        return objectMapper.readTree(temp);
      } catch (Exception ex2) {
        LOGGER.severe("❌ Échec total parsing JSON.");
        throw new RuntimeException(ex2);
      }
    }
  }

  private int findMatchingCloseBrace(String text, int start) {
    int depth = 0;
    for (int i = start; i < text.length(); i++) {
      if (text.charAt(i) == '{') depth++;
      else if (text.charAt(i) == '}') { depth--; if (depth == 0) return i; }
    }
    return -1;
  }

  private record Skeleton(String title, String description, String difficulty, String language, String functionSignature, List<String> concepts) {}
}