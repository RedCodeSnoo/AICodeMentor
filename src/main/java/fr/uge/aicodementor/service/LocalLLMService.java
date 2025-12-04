package fr.uge.aicodementor.service;

import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaOutput;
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

@ApplicationScoped
public class LocalLLMService implements LLMService {

  private static final int MAX_RETRIES = 3;
  private LlamaModel model;

  @Inject
  TestExecutionService testExecutionService;

  @PostConstruct
  public void init() {
    try {
      model = new LlamaModel(new ModelParameters().setModel("./models/qwen.gguf"));
      System.out.println("[LLMService] Modèle Qwen chargé !");
    } catch (Exception e) {
      throw new IllegalStateException("Impossible de charger Qwen.gguf", e);
    }
  }

  @PreDestroy
  public void destroy() {
    if (model != null) {
      model.close();
    }
  }

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt) {
    String lastResponse = null;
    String currentPrompt = prompt;

    for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
      try {
        System.out.println("[LLM] Tentative " + attempt + "/" + MAX_RETRIES);
        lastResponse = callModel(currentPrompt);

        LLMGenerationResultDTO dto = parseJSON(lastResponse);

        validateGeneratedCode(dto);

        System.out.println("[LLM] Succès : Exercice généré et validé !");
        return parseJSON(lastResponse);
      } catch (Exception e) {
        System.err.println("[LLM] Erreur tentative " + attempt + ": " + e.getMessage());
        currentPrompt = buildRetryPrompt(lastResponse, e.getMessage());
      }
    }
    return parseJSON(lastResponse);
//    throw new RuntimeException("Impossible de générer un JSON valide après " + MAX_RETRIES + " tentatives");
  }

  private void validateGeneratedCode(LLMGenerationResultDTO dto) {
    // Conversion DTO -> Entity (temporaire, sans ID) pour le service d'exécution
    List<TestCase> tempTestCases = dto.testCases().stream()
      .map(t -> {
        TestCase tc = new TestCase();
        tc.setJunitCode(t.junitCode());
        tc.setVisible(t.visible());
        return tc;
      })
      .collect(Collectors.toList());

    // Appel du service d'exécution (Celui qu'on a codé précédemment)
    SubmissionResultDTO executionResult = testExecutionService.executeCode(
      dto.solutionCode(),
      tempTestCases
    );

    if (!executionResult.success()) {
      // L'IA a généré du code cassé.
      // On récupère le feedback (ex: "cannot find symbol", "expected <2> but was <3>")
      throw new RuntimeException("Le code généré est invalide.\nRapport d'exécution :\n" + executionResult.feedback());
    }
  }

  private String callModel(String userPrompt) {
    String systemPrompt = """
                Tu es un générateur d'exercices Java.
                Réponds UNIQUEMENT avec un JSON valide sur UNE SEULE LIGNE.
                Format requis:
                {"title":"...","description":"...","difficulty":"EASY|MEDIUM|HARD","language":"JAVA",
                "functionSignature":"...","solutionCode":"...","testCases":[{"junitCode":"@Test void test()...","visible":true}]}
                Génère des tests unitaires JUnit 5 complets dans le champ junitCode. Ils ne doivent pas appeler la methode créé.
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
    }
    return sb.toString().replaceAll("(?s)```.*?\\n", "").trim();
  }

  private LLMGenerationResultDTO parseJSON(String raw) {
    int start = raw.indexOf('{');
    int end = raw.lastIndexOf('}');
    if (start < 0 || end <= start) {
      throw new RuntimeException("JSON non trouvé : " + raw);
    }

    JSONObject obj = new JSONObject(raw.substring(start, end + 1));
    String title = obj.getString("title").trim();
    String description = obj.getString("description").trim();
    String difficulty = obj.getString("difficulty").trim();
    String language = obj.getString("language").trim();
    String functionSignature = obj.getString("functionSignature").trim();
    String solutionCode = sanitizeCode(obj.getString("solutionCode").trim());

    JSONArray testCasesJson = obj.getJSONArray("testCases");
    List<LLMGenerationResultDTO.TestCaseDTO> testCases = new ArrayList<>();
    for (int i = 0; i < testCasesJson.length(); i++) {
      JSONObject t = testCasesJson.getJSONObject(i);
      testCases.add(new LLMGenerationResultDTO.TestCaseDTO(
        sanitizeCode(t.getString("junitCode").trim()),
        t.optBoolean("visible", true)
      ));
    }
    if (testCases.isEmpty()) {
      throw new RuntimeException("Aucun test case dans le JSON généré !");
    }
    return new LLMGenerationResultDTO(
      title, description, difficulty, language, functionSignature, solutionCode, testCases
    );
  }

  private String sanitizeCode(String rawCode) {
    if (rawCode == null) return "";



    StringBuilder body = new StringBuilder();

    // 2. Filtrer ligne par ligne
    rawCode.lines().forEach(line -> {
      String trimmed = line.trim();
      // On supprime les lignes package ET import
      if (!trimmed.startsWith("package ") && !trimmed.startsWith("import ")) {
        body.append(line).append("\n");
      }
    });

    return body.toString().trim();
  }

  private String buildRetryPrompt(String lastResponse, String error) {
    String snippet = (lastResponse != null && lastResponse.length() > 300)
      ? lastResponse.substring(0, 300)
      : (lastResponse != null ? lastResponse : "");
    return "Erreur: " + error + "\nRéponse invalide: " + snippet + "\nRefais un JSON complet et valide sur une seule ligne avec le champ junitCode.";
  }
}