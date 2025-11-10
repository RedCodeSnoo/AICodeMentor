package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import jakarta.enterprise.context.ApplicationScoped;
import org.hsqldb.error.Error;
import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

@ApplicationScoped
public class MockLLMService implements LLMService {

  private static final String API_URL = "http://localhost:11434/api/chat";
  private static final int MAX_RETRIES = 10;


  @Override
  public LLMGenerationResultDTO generateExercise(String prompt) {
    var attempt = 0;
    String lastResponse = null;
    Exception lastError = null;

    while (attempt < MAX_RETRIES) {
      attempt++;
      try {
        System.out.println("🧠 Tentative " + attempt + " de génération LLM...");
        lastResponse = callModel(prompt);
        System.out.println(lastResponse);
        return parseModelResponse(lastResponse);
      } catch (Exception e) {
        lastError = e;
        System.err.println("⚠️ Erreur de parsing JSON à la tentative " + attempt + ": " + e.getMessage());

        if (lastResponse != null) {
          prompt = makeCorrectionPrompt(lastResponse, e.getMessage());
        }
      }
    }

    throw new RuntimeException("❌ Le modèle a échoué à produire un JSON valide après " + MAX_RETRIES + " tentatives.", lastError);
  }



  private String callModel(String userPrompt) throws Exception {
    var client = HttpClient.newHttpClient();

    var systemPrompt = """
Tu es un assistant qui génère des exercices de programmation clairs et complets.
Réponds UNIQUEMENT avec un JSON complet et valide, sans texte ni balises, au format strict suivant :
{ "title": "...", "description": "...", "difficulty": "EASY|MEDIUM|HARD", "language": "JAVA|PYTHON|C",
"functionSignature": "...", "solutionCode": "...",
"testCases": [ { "input": "...", "expectedOutput": "...", "visible": true } ] }
Ne coupe jamais le JSON avant la fin, et termine toujours avec une accolade fermante "}".
""";

    // ✅ Construction du JSON sans concaténation manuelle
    var systemMsg = new JSONObject()
      .put("role", "system")
      .put("content", systemPrompt);

    var userMsg = new JSONObject()
      .put("role", "user")
      .put("content", userPrompt);

    var messages = List.of(systemMsg, userMsg);

    var requestBody = new JSONObject()
      .put("model", "phi3")
      .put("stream", false)
      .put("messages", messages);

    System.out.println("📤 Requête envoyée :");
    System.out.println(requestBody.toString(2));

    var request = HttpRequest.newBuilder()
      .uri(URI.create(API_URL))
      .header("Content-Type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString(requestBody.toString(), StandardCharsets.UTF_8))
      .build();

    var response = client.send(request, HttpResponse.BodyHandlers.ofString());
    var body = response.body();

    if (response.statusCode() != 200) {
      throw new RuntimeException("Erreur HTTP " + response.statusCode() + " : " + body);
    }

    if (!body.contains("message")) {
      throw new RuntimeException("Réponse inattendue du modèle : " + body);
    }

    var outer = new JSONObject(body);
    return outer.getJSONObject("message").getString("content");
  }

  private LLMGenerationResultDTO parseModelResponse(String rawContent) {
    Objects.requireNonNull(rawContent);

    if (rawContent.isBlank()) {
      throw new RuntimeException("Réponse vide du modèle !");
    }

    var content = rawContent
      .replaceAll("(?s)```json", "");

    int start = content.indexOf('{');
    int end = content.lastIndexOf('}');
    if (start == -1 || end == -1 || end <= start) {
      throw new RuntimeException("Impossible d'extraire un JSON valide dans la réponse : " + content);
    }
    content = content.substring(start, end + 1);

    JSONObject msgJson;
    try {
      msgJson = new JSONObject(content);
    } catch (Exception e) {
      throw new RuntimeException("Le modèle n'a pas renvoyé du JSON valide : " + content);
    }

    var title = msgJson.getString("title");
    var description = msgJson.getString("description");
    var difficulty = msgJson.getString("difficulty");
    var language = msgJson.getString("language");
    var functionSignature = msgJson.getString("functionSignature");
    var solutionCode = msgJson.getString("solutionCode");

    var testCasesJson = msgJson.getJSONArray("testCases");

    var testCases = IntStream.range(0, testCasesJson.length())
        .mapToObj(i -> {
          JSONObject t = testCasesJson.getJSONObject(i);
          return new LLMGenerationResultDTO.TestCaseDTO(
            t.getString("input"),
            t.getString("expectedOutput"),
            t.optBoolean("visible", true)
          );
        })
        .toList();

    return new LLMGenerationResultDTO(
      title,
      description,
      difficulty,
      language,
      functionSignature,
      solutionCode,
      testCases
    );
  }


  private String makeCorrectionPrompt(String invalidResponse, String errorMsg) {
    String snippet = invalidResponse.length() > 2000
      ? invalidResponse.substring(0, 2000) + "...(truncated)"
      : invalidResponse;

    return """
      Ta réponse précédente n'était pas un JSON valide.
      
      Voici ta réponse erronée :
      %s
      
      Erreur détectée :
      %s
      
      Merci de renvoyer UNIQUEMENT un JSON valide et complet au format :
      { "title": "...", "description": "...", "difficulty": "EASY|MEDIUM|HARD", "language": "JAVA|PYTHON|C",
      "functionSignature": "...", "solutionCode": "...",
      "testCases": [ { "input": "...", "expectedOutput": "...", "visible": true } ] }
      Ne renvoie ni texte, ni explication, ni balise de code.
      """.formatted(snippet, errorMsg);
  }


}