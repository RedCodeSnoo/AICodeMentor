package fr.uge.aicodementor.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.net.http.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;

@ApplicationScoped
public class LocalLLMService {

  private static final String API_URL = "http://localhost:11434/api/chat";

  public void testLLMConnection() {
    try {
      var client = HttpClient.newHttpClient();

      var json = """
        {
          "model": "phi3",
          "messages": [
            {"role": "user", "content": "Dis-moi bonjour depuis le LLM local."}
          ]
        }
      """;

      var request = HttpRequest.newBuilder()
        .uri(URI.create(API_URL))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
        .build();

      var response = client.send(request, HttpResponse.BodyHandlers.ofString());

      System.out.println("✅ Réponse du modèle local :");
      System.out.println(response.body());

    } catch (Exception e) {
      System.err.println("❌ Erreur : impossible de contacter le LLM local");
      e.printStackTrace();
    }
  }
}
