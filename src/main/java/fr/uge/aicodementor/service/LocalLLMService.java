package fr.uge.aicodementor.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.service.llm.LanguageStrategy;
import fr.uge.aicodementor.service.llm.LanguageStrategyFactory;
import fr.uge.aicodementor.service.llm.LlamaClient;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Pattern;

@ApplicationScoped
@SuppressWarnings("unused") // Justification: Bean injecté par CDI via ses interfaces
public class LocalLLMService implements
  ExerciseGenerator,
  ExerciseRefiner,
  HintProvider,
  LLMStreamer,
  ExerciseAssembler {

  private static final Logger logger = LoggerFactory.getLogger(LocalLLMService.class);
  private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```(?:java|python|javascript|js|c|cpp)?(.*?)```", Pattern.DOTALL);
  private static final Pattern METHOD_NAME_PATTERN = Pattern.compile("(\\w+)\\s*\\(");

  private final ObjectMapper mapper = new ObjectMapper();

  @Inject
  @SuppressWarnings("unused") // Justification: Champ injecté par CDI
  private LlamaClient llmClient;

  @Inject
  @SuppressWarnings("unused") // Justification: Champ injecté par CDI
  private LanguageStrategyFactory strategyFactory;

  private static final String PROMPT_SKELETON = """
    You are a Coding Architect. Output valid JSON.
    Format: {"title":"...","description":"...","difficulty":"CALCULATED_LEVEL","language":"...","functionSignature":"...", "concepts": ["...", "..."]}
    Constraint: Title and Description in FRENCH.
    DIFFICULTY RULES:
    - Analyze the algorithmic complexity.
    - L1: Beginner (loops, if/else).
    - L2: Intermediate (arrays, lists, basic objects).
    - L3: Advanced (maps, sets, recursion, streams).
    - M1: Expert (trees, graphs, dynamic programming).
    
    CODE CONSTRAINTS (functionSignature):
    1. GENERAL RULE: If the exercise requires a custom data structure (e.g. Node), define it BEFORE the main function/class.
    2. JAVA: Use Interface types (List, Map). Semicolons mandatory.
    3. PYTHON: Use 'pass' for empty bodies.
    4. C: Typedef struct BEFORE function.
    5. JS: Function or class. No types.
    """;

  private static final String PROMPT_HINT_SYSTEM = """
    Tu es un assistant pédagogique expert.
    Ta mission: aider un étudiant bloqué avec un INDICE SUBTIL.
    RÈGLES: 1 phrase max en FRANÇAIS. Pas de réponse directe.
    """;

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt, Language language) {
    Objects.requireNonNull(prompt);
    Objects.requireNonNull(language);
    var strategy = strategyFactory.get(language);

    try (var scope = Executors.newVirtualThreadPerTaskExecutor()) {
      var skeleton = generateSkeleton(prompt, language);

      var solutionFuture = scope.submit(() -> generateSolution(skeleton, strategy));
      var testsFuture = scope.submit(() -> generateTests(skeleton, strategy));

      return new LLMGenerationResultDTO(
        skeleton.title(), skeleton.description(), skeleton.difficulty(), language.name(),
        skeleton.functionSignature(), solutionFuture.get(), skeleton.concepts(), testsFuture.get()
      );
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RuntimeException("Génération interrompue", e);
    } catch (ExecutionException e) {
      throw new RuntimeException("Echec de la génération asynchrone", e.getCause());
    }
  }

  @Override
  public String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context) {
    Objects.requireNonNull(targetType);
    Objects.requireNonNull(instruction);
    Objects.requireNonNull(context);
    logger.info("Modification type: {} for language: {}", targetType, context.language());

    return switch (targetType) {
      case "TITLE" -> modifyTitle(currentContent, instruction);
      case "DESCRIPTION" -> modifyDescription(currentContent, instruction);
      case "REGENERATE_TESTS" -> regenerateTests(currentContent, instruction, context);
      default -> applyStandardModification(targetType, instruction, currentContent, context);
    };
  }

  @Override
  public void stream(GenerationStep step, String input, Language language, Consumer<String> onToken) {
    Objects.requireNonNull(step);
    Objects.requireNonNull(input);
    Objects.requireNonNull(onToken);

    if (step == GenerationStep.SKELETON) {
      llmClient.stream(PROMPT_SKELETON, "Subject: " + input + "\nLanguage: " + language, onToken);
      return;
    }

    var skeleton = mapJsonToSkeleton(parseJsonSafe(input));
    var userPrompt = "Sig:\n" + skeleton.functionSignature() + "\nDesc:\n" + skeleton.description();
    var strategy = strategyFactory.get(language);

    if (step == GenerationStep.SOLUTION) {
      llmClient.stream(strategy.solutionProvider().getSolutionPrompt(), userPrompt, onToken);
    } else if (step == GenerationStep.TESTS) {
      var methodName = extractMethodName(skeleton.functionSignature());
      llmClient.stream(strategy.testProvider().getTestPrompt(methodName, 3), userPrompt, onToken);
    }
  }

  @Override
  public LLMGenerationResultDTO assemble(String jsonSkeleton, String solutionCode, String testsCode) {
    logger.info("Début assemblage exercice...");
    var skeleton = mapJsonToSkeleton(parseJsonSafe(jsonSkeleton));
    var languageStr = skeleton.language() != null ? skeleton.language().trim().toUpperCase() : "JAVA";

    Language lang;
    try {
      lang = Language.valueOf(languageStr);
    } catch (IllegalArgumentException e) {
      lang = Language.JAVA;
    }

    var strategy = strategyFactory.get(lang);
    var cleanSolution = strategy.cleaner().cleanResult(extractCode(solutionCode), "SOLUTION");

    return new LLMGenerationResultDTO(
      skeleton.title(), skeleton.description(), skeleton.difficulty(), skeleton.language(),
      skeleton.functionSignature(), cleanSolution, skeleton.concepts(),
      strategy.parser().parseTests(extractCode(testsCode))
    );
  }

  @Override
  public String generateHint(String desc, String sol, String code, String fail, String err) {
    var prompt = "CTX: " + desc + "\nSOL: " + sol + "\nCODE: " + code + "\nFAIL: " + fail + "\nERR: " + err;
    return llmClient.generate(PROMPT_HINT_SYSTEM, prompt, 256, 0.7f).trim();
  }

  // --- PRIVATE HELPERS (Generation) ---

  private Skeleton generateSkeleton(String prompt, Language language) {
    var userPrompt = "Subject: " + prompt + "\nLanguage: " + language;
    var jsonSkeleton = llmClient.generate(PROMPT_SKELETON, userPrompt, 1500, 0.1f);
    return mapJsonToSkeleton(parseJsonSafe(jsonSkeleton));
  }

  private String generateSolution(Skeleton skeleton, LanguageStrategy strategy) {
    var userPrompt = "Sig:\n" + skeleton.functionSignature() + "\nDesc:\n" + skeleton.description();
    var rawCode = extractCode(llmClient.generate(strategy.solutionProvider().getSolutionPrompt(), userPrompt, 2048, 0.4f));
    return strategy.cleaner().cleanResult(rawCode, "SOLUTION");
  }

  private List<TestCaseDTO> generateTests(Skeleton skeleton, LanguageStrategy strategy) {
    var methodName = extractMethodName(skeleton.functionSignature());
    var userPrompt = "Sig:\n" + skeleton.functionSignature() + "\nDesc:\n" + skeleton.description();
    var rawResult = llmClient.generate(strategy.testProvider().getTestPrompt(methodName, 3), userPrompt, 4096, 0.5f);
    return strategy.parser().parseTests(extractCode(rawResult));
  }

  // --- PRIVATE HELPERS (Modification) ---

  private String modifyTitle(String currentContent, String instruction) {
    var userPrompt = "Title: " + currentContent + "\nInstruction: " + instruction;
    var raw = llmClient.generate("Rename exercise in French. Max 10 words. OUTPUT ONLY TITLE.", userPrompt, 128, 0.7f);
    return cleanFiller(raw).replaceAll("(?i)^(titre|title)\\s*:\\s*", "").replace("\"", "").trim();
  }

  private String modifyDescription(String currentContent, String instruction) {
    var userPrompt = "Original:\n" + currentContent + "\nInstruction:\n" + instruction;
    var raw = llmClient.generate("Rewrite text in French. Output ONLY new text.", userPrompt, 1024, 0.7f);
    return cleanFiller(raw).replace("```", "").trim();
  }

  private String regenerateTests(String currentContent, String instruction, ExerciseContext context) {
    var strategy = strategyFactory.get(context.language());
    var methodName = extractMethodName(context.signature());
    var systemPrompt = strategy.testProvider().getTestPrompt(methodName, 3);

    var userPrompt = "Signature:\n" + context.signature() +
      "\nDescription:\n" + context.description() +
      "\nReference Solution:\n" + currentContent +
      "\nInstruction:\nRegenerate ALL tests to match this solution. " + instruction;

    return extractCode(llmClient.generate(systemPrompt, userPrompt, 4096, 0.5f));
  }

  private String applyStandardModification(String targetType, String instruction, String currentContent, ExerciseContext context) {
    var strategy = strategyFactory.get(context.language());
    var promptInfo = strategy.modifier().getModificationPrompt(targetType, context, currentContent, instruction);
    var rawResult = llmClient.generate(promptInfo.system(), promptInfo.user(), 2048, 0.3f);
    return strategy.cleaner().cleanResult(extractCode(rawResult), targetType);
  }

  // --- PRIVATE HELPERS (Utils) ---

  private JsonNode parseJsonSafe(String text) {
    if (text == null || text.isBlank()) return mapper.createObjectNode();
    int start = text.indexOf('{');
    int end = text.lastIndexOf('}');
    if (start == -1 || end == -1) return mapper.createObjectNode();
    String jsonString = text.substring(start, end + 1);
    try {
      return mapper.readTree(jsonString);
    } catch (JsonProcessingException firstError) {
      logger.warn("⚠️ JSON invalide, tentative de réparation...");
      try {
        var fixedJson = jsonString.replace("\n", "\\n");
        return mapper.readTree(fixedJson);
      } catch (JsonProcessingException secondError) {
        logger.error("❌ Echec parsing JSON: {}", secondError.getMessage());
        return mapper.createObjectNode();
      }
    }
  }

  private Skeleton mapJsonToSkeleton(JsonNode json) {
    var sig = json.path("functionSignature").asText("void t()").replace("...", "/* code */").trim();
    var langStr = json.path("language").asText("JAVA").trim();

    if ("JAVA".equalsIgnoreCase(langStr) && !isFullJavaSignature(sig)) {
      sig = "public static " + sig;
    }

    var concepts = new ArrayList<String>();
    json.path("concepts").forEach(n -> concepts.add(n.asText()));

    return new Skeleton(
      json.path("title").asText("Exercice").trim(),
      json.path("description").asText("").trim(),
      json.path("difficulty").asText("L1").trim().toUpperCase(),
      langStr.toUpperCase(),
      sig,
      concepts
    );
  }

  private boolean isFullJavaSignature(String sig) {
    return sig.contains("class ") || sig.contains("record ") || sig.contains("static");
  }

  private String extractCode(String text) {
    if (text == null) return "";
    var matcher = CODE_BLOCK_PATTERN.matcher(text);
    if (matcher.find()) {
      return matcher.group(1).trim();
    }
    return text.replaceAll("```(?:java|python|javascript|js|c|cpp)?", "").replace("```", "").trim();
  }

  private static String extractMethodName(String sig) {
    var matcher = METHOD_NAME_PATTERN.matcher(Objects.requireNonNullElse(sig, ""));
    return matcher.find() ? matcher.group(1) : "";
  }

  private String cleanFiller(String text) {
    return text == null ? "" : text.replaceAll("(?i)^(bien s[uû]r|voici|ok|d'accord).*?[:\\n]\\s*", "").replace("\"", "").trim();
  }

  private record Skeleton(String title, String description, String difficulty, String language,
                          String functionSignature, List<String> concepts) {}
}