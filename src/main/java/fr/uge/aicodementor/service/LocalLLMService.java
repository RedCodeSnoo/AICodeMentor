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
  private static final String MODEL_PATH = "./models/qwen.gguf";

  private final BlockingQueue<LlamaModel> modelPool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> allModels = new ArrayList<>();
  private final ReentrantLock destroyLock = new ReentrantLock();

  private final ObjectMapper objectMapper = new ObjectMapper();


  @PostConstruct
  public void init() {
    LOGGER.info("🔥 [LLM] Initialisation du pool (" + POOL_SIZE + " instances)...");
    var gpuParams = new ModelParameters()
      .setModel(MODEL_PATH)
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
            .setModel(MODEL_PATH)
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
      LOGGER.info("   -> Titre : " + skeleton.title());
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
  public String generateHint(String description, String studentCode, String failingTest, String error) {
    Objects.requireNonNull(description);
    Objects.requireNonNull(studentCode);
    Objects.requireNonNull(failingTest);
    Objects.requireNonNull(error);
    var systemPrompt = """
              You are a concise pedagogical tutor.
              Your role is to provide A SINGLE textual hint to help a stuck student.

              STRICT OUTPUT RULES:
              1. LANGUAGE: The output MUST be in FRENCH.
              2. NO CODE: Do NOT write any Java code or ``` blocks. Absolutely forbidden.
              3. LENGTH: Maximum 2 short sentences.
              4. CONTENT: Ask a guiding question or point out the forgotten edge case (e.g., "As-tu pensé aux listes vides ?").
              5. NO SOLUTION: Do NOT give the corrected code.
              6. NO FILLER: Do not start with "Here is a hint" or "Voici un indice". Start directly with the hint.
              """;
    var userPrompt = String.format(
      "CONTEXTE :\n%s\n\nCODE ÉTUDIANT :\n%s\n\nERREUR :\n%s\n\nCODE DU TEST :\n%s",
      description, studentCode, error, failingTest
    );
    LOGGER.info("🤖 Génération d'indice (Mode Cerveau Anglais -> Sortie FR)...");
    return cleanConversationalFiller(queryRawText(systemPrompt, userPrompt, 128, 0.7f));
  }


  @Override
  public String refineTitle(String current, String instruction) {
    Objects.requireNonNull(current);
    Objects.requireNonNull(instruction);
    return cleanConversationalFiller(queryRawText("""
      You are a Pedagogical Editor. Task: Rename the exercise.
      Format: Plain text (French). Max 10 words. Constraint: OUTPUT ONLY THE TITLE.
      """, "Titre actuel: " + current + "\nInstruction: " + instruction + "\nNouveau titre :", 128, 0.7f));
  }

  @Override
  public String refineDescription(String current, String instruction) {
    Objects.requireNonNull(current);
    Objects.requireNonNull(instruction);
    return cleanConversationalFiller(queryRawText("""
      You are a Text Editor. Task: Rewrite the text.
      Output: The new text ONLY. Constraint: NO conversational filler.
      """, "ORIGINAL:\n" + current + "\nINSTRUCTION:\n" + instruction + "\nMODIFIÉ :", 1024, 0.7f));
  }

  @Override
  public String refineSignature(String current, String instruction) {
    Objects.requireNonNull(current);
    Objects.requireNonNull(instruction);
    var res = queryRawText("""
      You are a Java Architect. Task: Modify the method signature.
      Constraint: Output ONLY the method signature (no class, no body).
      Constraint: Ensure the method is STATIC (e.g. public static int add(int a, int b)).
      """, "Signature: " + current + "\nInstruction: " + instruction + "\nNew Signature :", 256, 0.2f);
    return cleanConversationalFiller(res).replace(";", "").trim();
  }

  @Override
  public String refineSolution(String currentCode, String signature, String instruction) {
    Objects.requireNonNull(currentCode);
    Objects.requireNonNull(signature);
    Objects.requireNonNull(instruction);
    return extractJavaCode(queryRawText("""
      You are a Senior Java Expert. Task: Modify code.
      Format: Markdown block (```java).
      Constraint: FULL CODE ONLY.
      Constraint: OUTPUT ONLY THE METHOD. NO CLASS WRAPPER.
      Constraint: The method MUST be STATIC.
      """, "Signature:\n" + signature + "\nCode:\n" + currentCode + "\nInstruction:\n" + instruction, 2048, 0.2f));
  }

  @Override
  public String refineTest(String currentTest, String context, String signature, String description, String instruction) {
    Objects.requireNonNull(currentTest);
    Objects.requireNonNull(context);
    Objects.requireNonNull(signature);
    Objects.requireNonNull(description);
    Objects.requireNonNull(instruction);
    var raw = queryRawText("""
      You are a JUnit 5 Expert. Task: Modify unit test.
      Format: Markdown block (```java). Constraint: @Test method only.
      """, "Context:\n" + description + "\nTest:\n" + currentTest + "\nInstruction:\n" + instruction, 2048, 0.4f);

    var code = extractJavaCode(raw);
    return code.replaceAll("import .*?;", "").trim();
  }

  private Skeleton generateSkeleton(String prompt) {
    var system = """
      You are a Java Architect. Output valid JSON.
      Format: {"title":"...","description":"...","difficulty":"EASY","language":"JAVA","functionSignature":"...", "concepts": ["...", "..."]}
      Constraint: Title and Description in FRENCH. concepts is a list of strings.
      
      CRITICAL CODE CONSTRAINTS:
      1. functionSignature MUST be a single METHOD SIGNATURE (e.g. "public static int sum(int[] arr)").
      2. DO NOT generate a class wrapper.
      3. DO NOT include method body in signature (use "throws Exception" if needed, but no {}).

      CRITICAL JSON CONSTRAINTS:
      1. Do NOT use real line breaks inside strings. Use \\n.
      2. ESCAPE all double quotes inside code strings (e.g. "msg" -> \\"msg\\").
      3. Output MUST be a single valid JSON object.
      """;
    var raw = queryRawText(system, "Subject: " + prompt, 1500, 0.1f);
    var json = parseJsonSafe(raw);
    var signature = "public static void todo()";
    if (json.has("functionSignature")) {
      var node = json.get("functionSignature");
      var rawSig = (node.isArray() && !node.isEmpty()) ? node.get(0).asText() : node.asText();
      if (!rawSig.contains("class")) {
        signature = rawSig.replace(";", "").trim();
      }
    }
    var concepts = new ArrayList<String>();
    if (json.has("concepts") && json.get("concepts").isArray()) {
      json.get("concepts").forEach(n -> concepts.add(n.asText()));
    }
    return new Skeleton(
      json.path("title").asText("Exercice"),
      json.path("description").asText(""),
      "EASY", "JAVA", signature, concepts
    );
  }

  private String generateSolution(Skeleton skel) {
    LOGGER.info("   -> Thread Solution");
    return extractJavaCode(queryRawText("""
      Senior Java Expert. Write implementation. Markdown java.
      Constraint: NO TODOs. FULL CODE.
      Constraint: OUTPUT ONLY THE METHOD. NO CLASS WRAPPER.
      Constraint: The method MUST be STATIC.
      Constraint: Respect the signature provided below.
      """, "Signature:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), 2048, 0.4f));
  }

  private List<TestCaseDTO> generateTests(Skeleton skel, int nbTests) {
    LOGGER.info("   -> Thread Tests (" + nbTests + ")");
    var methodName = extractMethodName(skel.functionSignature());

    var prompt = String.format(
      "QA Expert. Write %d JUnit 5 tests. Markdown java. " +
        "Constraint: Test ONLY the method '%s'. " +
        "Constraint: Call the method DIRECTLY like '%s(...)', NEVER use a class prefix like 'Solution.%s(...)'. " +
        "Constraint: NO CLASS WRAPPER. Just the @Test methods. " +
        "Constraint: USE JUnit 5 assertions: 'assertEquals(expected, actual)', 'assertTrue(...)'. NEVER use 'assert'. " +
        "Constraint: ALWAYS add 'throws Exception' to the test method signature.",
      nbTests, methodName, methodName, methodName);

    var raw = queryRawText(prompt, "Signature:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description(), nbTests > 2 ? 4096 : 2048, 0.5f);
    var fullCode = extractJavaCode(raw);
    if (methodName != null && !methodName.isEmpty()) {
      fullCode = fullCode.replaceAll("\\b[A-Z]\\w+\\." + Pattern.quote(methodName) + "\\(", methodName + "(");
    }
    var tests = new ArrayList<TestCaseDTO>();
    var parts = fullCode.split("@Test");
    for (var i = 1; i < parts.length; i++) {
      var part = parts[i].trim();
      var openIndex = part.indexOf('{');
      if (openIndex != -1) {
        var closeIndex = findMatchingCloseBrace(part, openIndex);
        if (closeIndex != -1) {
          var methodBody = part.substring(0, closeIndex + 1);
          if (!methodBody.contains("throws Exception")) {
            methodBody = methodBody.replaceFirst("\\)\\s*\\{", ") throws Exception {");
          }
          methodBody = methodBody.replaceAll("assert\\s+(\\w+)\\s*==\\s*([^:;]+)(?:\\s*:[^;]+)?;", "assertEquals($2, $1);");
          var finalCode = "@Test\n" + methodBody;
          tests.add(new TestCaseDTO(finalCode, true));
        }
      }
    }
    if (tests.isEmpty()) {
      String cleanedCode = fullCode.replaceAll("import .*?;", "").trim();
      tests.add(new TestCaseDTO(cleanedCode, true));
    }
    return tests;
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
  }

  private String extractJavaCode(String text) {
    var m = Pattern.compile("```java(.*?)```", Pattern.DOTALL).matcher(text);
    return m.find() ? m.group(1).trim() : text.replace("```", "").trim();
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
      LOGGER.warning("⚠️ JSON malformé. Tentative de réparation...");
      var temp = jsonString.replace("\n", "\\n").replace("\r", "");
      try {
        return objectMapper.readTree(temp);
      } catch (Exception ex2) {
        LOGGER.severe("❌ Échec total parsing JSON.");
        throw new RuntimeException(ex2);
      }
    }
  }

  private int findMatchingCloseBrace(String text, int start) {
    var depth = 0;
    for (var i = start; i < text.length(); i++) {
      if (text.charAt(i) == '{') depth++;
      else if (text.charAt(i) == '}') { depth--; if (depth == 0) return i; }
    }
    return -1;
  }

  private record Skeleton(String title, String description, String difficulty, String language, String functionSignature, List<String> concepts) {}
}