package fr.uge.aicodementor.service.llm;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import java.util.function.Consumer;

@Alternative
@Priority(2000) // Priorité élevée pour remplacer le vrai LlamaClient lors des tests Quarkus/Helidon
@ApplicationScoped
public class FakeLlamaClient extends LlamaClient {

  // Simule l'initialisation du modèle (ne fait rien pour éviter le chargement lourd en mémoire).
  @Override
  public void init() {
    System.out.println(">>> FAKE LLM INIT : OK (Mode Test Intégration)");
  }

  // Simule la libération des ressources (inutile ici car pas de pointeurs natifs).
  @Override
  public void destroy() {
  }

  // Simule une génération de texte synchrone (bloquante).
  // Analyse le prompt pour renvoyer une réponse "en dur" adaptée au contexte (Titre, Indice, etc.).
  @Override
  public String generate(String systemPrompt, String userPrompt, int maxTokens, float temperature) {
    var systemLower = systemPrompt.toLowerCase();

    // 1. Cas : Modification de TITRE
    if (systemLower.contains("title") || systemLower.contains("titre")) {
      return "Titre Modifié";
    }

    // 2. Cas : Génération d'INDICE (Hint)
    if (systemLower.contains("hint") || systemLower.contains("indice")) {
      return "Indice: Regarde la boucle.";
    }

    // 3. Cas : Réécriture ou DESCRIPTION
    if (systemLower.contains("description") || systemLower.contains("rewrite") || systemLower.contains("résumé")) {
      return "Description modifiée par le FakeLLM";
    }

    // 4. Cas par défaut : Retourne un bout de code Java générique
    return """
           ```java
           public static void solution() { /* Code par défaut */ }
           ```
           """;
  }

  // Simule une génération de texte en streaming (token par token).
  // Utilise le prompt système pour déterminer quelle étape de la génération simuler (Squelette, Solution, Tests).
  @Override
  public void stream(String systemPrompt, String userPrompt, float temperature, Consumer<String> onToken) {
    var systemLower = systemPrompt.toLowerCase();

    // 1. Cas : Génération du SQUELETTE (JSON)
    // Détecté si le prompt demande du JSON ou mentionne le format
    if (systemLower.contains("json") || systemLower.contains("format") || systemLower.contains("structure")) {
      var fakeJson = """
            {
                "title": "Exo Test",
                "description": "Desc test",
                "difficulty": "L1",
                "language": "JAVA",
                "functionSignature": "void f()",
                "concepts": ["Loop"]
            }
            """;
      onToken.accept(fakeJson);
    }
    // 2. Cas : Génération de la SOLUTION
    else if (systemLower.contains("solution") || systemLower.contains("implémentation") || systemLower.contains("correction")) {
      onToken.accept("public static void f() { /* Solution code */ }");
    }
    // 3. Cas : Génération des TESTS UNITAIRES (par défaut)
    else {
      onToken.accept("""
          @Test
          public void testFake() {
              // Test généré par FakeLlamaClient
          }
          """);
    }
  }
}