package fr.uge.aicodementor.service;

import java.io.IOException;

public final class OllamaInstaller {

  private OllamaInstaller() {}

  public static void ensureOllamaInstalled() {
    try {
      // Vérifie si ollama est déjà installé
      var process = new ProcessBuilder("which", "ollama").start();
      if (process.waitFor() != 0) {
        System.out.println("⚙️ Ollama non trouvé — installation en cours...");
        new ProcessBuilder("bash", "-c", "curl -fsSL https://ollama.com/install.sh | sh")
          .inheritIO()
          .start()
          .waitFor();
      }

      // Démarre le serveur Ollama si nécessaire
      new ProcessBuilder("ollama", "serve")
        .inheritIO()
        .start();

      // Télécharge un petit modèle
      System.out.println("📦 Téléchargement du modèle léger Phi3 (≈1.4 Go)");
      new ProcessBuilder("ollama", "pull", "phi3")
        .inheritIO()
        .start()
        .waitFor();

      System.out.println("✅ Ollama prêt sur http://localhost:11434");
    } catch (IOException | InterruptedException e) {
      throw new RuntimeException("Erreur durant l'installation d'Ollama", e);
    }
  }
}
