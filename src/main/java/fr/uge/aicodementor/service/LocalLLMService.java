package fr.uge.aicodementor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.entity.Language;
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
public class LocalLLMService implements
  ExerciseGenerator,
  ExerciseRefiner,
  HintProvider,
  LLMStreamer,
  ExerciseAssembler {

  private static final Logger logger = LoggerFactory.getLogger(LocalLLMService.class);
  private final ObjectMapper mapper = new ObjectMapper();

  @Inject LlamaClient llmClient;
  @Inject LanguageStrategyFactory strategyFactory;

  private static final String PROMPT_SKELETON = """
    You are a Coding Architect. Output valid JSON.
    Format: {"title":"...","description":"...","difficulty":"L1","language":"...","functionSignature":"...", "concepts": ["...", "..."]}
    Constraint: Title and Description in FRENCH.
    DIFFICULTY RULES: L1: Beginner, L2: Intermediate, L3: Advanced, M1: Expert.
    
    CODE CONSTRAINTS (functionSignature):
    1. GENERAL RULE: If the exercise requires a custom data structure (e.g. Node), define it BEFORE the main function/class.
    
    2. LANGUAGE SPECIFICS:
       - JAVA: 
           * SYNTAX: VALID JAVA SYNTAX IS MANDATORY. You MUST use semicolons ';' at the end of fields and statements.
           * COLLECTIONS RULE: ALWAYS use Interfaces (List, Set, Map) for parameters and return types. NEVER use concrete types (ArrayList, HashMap, HashSet).
           * MUTABILITY RULE: If the object needs to change state (add/remove items, setters), USE 'public static class'.
           * IMMUTABILITY RULE: USE 'public static record' ONLY for pure data carriers.
           * SKELETON BODIES: Methods MUST have a body. Use '{}' for void, 'return 0/null/false;' for others. NO logic.
           
       - PYTHON: 
           * Define 'class Name:'. Use 'pass' or 'return ...'.
           
       - C: 
           * 'typedef struct {...} Name;' BEFORE function prototype.
           
       - JAVASCRIPT: 
           * FUNCTIONAL: Use 'function name() {}'.
           * OOP: Use 'class Name { ... }'.
           * METHODS: MUST have an empty body '{}'. DO NOT use semicolons ';' after method signatures.
           * BAD: 'push(val);' -> GOOD: 'push(val) {}'
    """;

  private static final String PROMPT_HINT_SYSTEM = """
    Tu es un assistant pédagogique expert.
    Ta mission: aider un étudiant bloqué avec un INDICE SUBTIL.
    RÈGLES: 1 phrase max en FRANÇAIS. Pas de réponse directe.
    """;

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt, Language language) {
    Objects.requireNonNull(prompt);
    var strategy = strategyFactory.get(language);

    try (var scope = Executors.newVirtualThreadPerTaskExecutor()) {
      var jsonSkeleton = llmClient.generate(PROMPT_SKELETON, "Subject: " + prompt + "\nLanguage: " + language, 1500, 0.1f);
      var skel = mapJsonToSkeleton(parseJsonSafe(jsonSkeleton));

      var fSol = scope.submit(() -> {
        var usr = "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description();
        var rawCode = extractCode(llmClient.generate(strategy.solutionProvider().getSolutionPrompt(), usr, 2048, 0.4f));
        return strategy.cleaner().cleanResult(rawCode, "SOLUTION");
      });

      var fTest = scope.submit(() -> {
        var name = extractMethodName(skel.functionSignature());
        var usr = "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description();
        return strategy.parser().parseTests(extractCode(llmClient.generate(strategy.testProvider().getTestPrompt(name, 3), usr, 4096, 0.5f)));
      });

      return new LLMGenerationResultDTO(
        skel.title(), skel.description(), skel.difficulty(), language.name(),
        skel.functionSignature(), fSol.get(), skel.concepts(), fTest.get()
      );
    } catch (InterruptedException | ExecutionException e) {
      throw new RuntimeException("Echec génération", e);
    }
  }

  @Override
  public String modifyExercise(String targetType, String instruction, String currentContent, ExerciseContext context) {
    Objects.requireNonNull(targetType);
    Objects.requireNonNull(instruction);
    Objects.requireNonNull(context);

    logger.info("Modification exercise type: {} for language: {}", targetType, context.language());

    if ("TITLE".equals(targetType)) {
      var raw = llmClient.generate("Rename exercise in French. Max 10 words. OUTPUT ONLY TITLE.",
        "Title: " + currentContent + "\nInstruction: " + instruction, 128, 0.7f);
      return cleanFiller(raw).replaceAll("(?i)^(titre|title)\\s*:\\s*", "").replace("\"", "").trim();
    }

    if ("DESCRIPTION".equals(targetType)) {
      return cleanFiller(llmClient.generate("Rewrite text in French. Output ONLY new text.",
        "Original:\n" + currentContent + "\nInstruction:\n" + instruction, 1024, 0.7f)).replace("```", "").trim();
    }

    var strategy = strategyFactory.get(context.language());
    var promptInfo = strategy.modifier().getModificationPrompt(targetType, context, currentContent, instruction);
    var rawResult = llmClient.generate(promptInfo.system(), promptInfo.user(), 2048, 0.3f);

    return strategy.cleaner().cleanResult(extractCode(rawResult), targetType);
  }

  @Override
  public void stream(GenerationStep step, String input, Language language, Consumer<String> onToken) {
    Objects.requireNonNull(step);
    Objects.requireNonNull(input);
    Objects.requireNonNull(onToken);

    switch (step) {
      case SKELETON -> llmClient.stream(PROMPT_SKELETON, "Subject: " + input + "\nLanguage: " + language, onToken);

      case SOLUTION -> {
        var skel = mapJsonToSkeleton(parseJsonSafe(input));
        var usr = "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description();
        llmClient.stream(strategyFactory.get(language).solutionProvider().getSolutionPrompt(), usr, onToken);
      }

      case TESTS -> {
        var skel = mapJsonToSkeleton(parseJsonSafe(input));
        var name = extractMethodName(skel.functionSignature());
        var usr = "Sig:\n" + skel.functionSignature() + "\nDesc:\n" + skel.description();
        llmClient.stream(strategyFactory.get(language).testProvider().getTestPrompt(name, 3), usr, onToken);
      }
    }
  }

  @Override
  public LLMGenerationResultDTO assemble(String jsonSkeleton, String solutionCode, String testsCode) {
    var skel = mapJsonToSkeleton(parseJsonSafe(jsonSkeleton));
    var strategy = strategyFactory.get(Language.valueOf(skel.language()));

    var cleanSolution = strategy.cleaner().cleanResult(extractCode(solutionCode), "SOLUTION");

    return new LLMGenerationResultDTO(
      skel.title(), skel.description(), skel.difficulty(), skel.language(),
      skel.functionSignature(), cleanSolution, skel.concepts(),
      strategy.parser().parseTests(extractCode(testsCode))
    );
  }

  @Override
  public String generateHint(String d, String s, String c, String f, String e) {
    return llmClient.generate(PROMPT_HINT_SYSTEM, "CTX: " + d + "\nSOL: " + s + "\nCODE: " + c + "\nFAIL: " + f + "\nERR: " + e, 256, 0.7f).trim();
  }

  private JsonNode parseJsonSafe(String t) {
    try {
      int s = t.indexOf('{'), e = t.lastIndexOf('}');
      if (s == -1) return mapper.createObjectNode();
      return mapper.readTree(t.substring(s, e + 1));
    } catch (Exception e) {
      return mapper.createObjectNode();
    }
  }

  private Skeleton mapJsonToSkeleton(JsonNode j) {
    var s = j.path("functionSignature").asText("void t()")
      .replace("...", "/* votre code ici */")
      .trim();

    var l = j.path("language").asText("JAVA");

    if ("JAVA".equalsIgnoreCase(l) && !s.contains("class ") && !s.contains("record ") && !s.contains("static")) {
      s = "public static " + s;
    }

    var c = new ArrayList<String>();
    j.path("concepts").forEach(n -> c.add(n.asText()));

    return new Skeleton(
      j.path("title").asText("Ex"),
      j.path("description").asText(""),
      j.path("difficulty").asText("L1").toUpperCase(),
      l.toUpperCase(),
      s, c
    );
  }

  private String extractCode(String t) {
    var m = Pattern.compile("```(?:java|python|javascript|js|c|cpp)?(.*?)```", Pattern.DOTALL).matcher(t == null ? "" : t);
    return m.find() ? m.group(1).trim() : (t == null ? "" : t).replace("```", "").trim();
  }

  private static String extractMethodName(String s) {
    var m = Pattern.compile("(\\w+)\\s*\\(").matcher(s == null ? "" : s);
    return m.find() ? m.group(1) : "";
  }

  private String cleanFiller(String t) {
    return t == null ? "" : t.replaceAll("(?i)^(bien s[uû]r|voici|ok|d'accord).*?[:\\n]\\s*", "").replace("\"", "").trim();
  }

  private record Skeleton(String title, String description, String difficulty, String language,
                          String functionSignature, List<String> concepts) {
  }
}