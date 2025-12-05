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
    String solutionCode = obj.getString("solutionCode").trim();

    JSONArray testCasesJson = obj.getJSONArray("testCases");
    List<LLMGenerationResultDTO.TestCaseDTO> testCases = new ArrayList<>();
    for (int i = 0; i < testCasesJson.length(); i++) {
      JSONObject t = testCasesJson.getJSONObject(i);
      testCases.add(new LLMGenerationResultDTO.TestCaseDTO(
        t.getString("junitCode").trim(),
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


  private String buildRetryPrompt(String lastResponse, String error) {
    String snippet = (lastResponse != null && lastResponse.length() > 300)
      ? lastResponse.substring(0, 300)
      : (lastResponse != null ? lastResponse : "");
    return "Erreur: " + error + "\nRéponse invalide: " + snippet + "\nRefais un JSON complet et valide sur une seule ligne avec le champ junitCode.";
  }
}