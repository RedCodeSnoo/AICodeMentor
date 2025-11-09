package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;

@ApplicationScoped
public class MockLLMService implements LLMService {

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt) {
    try {
      Thread.sleep(1500);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }

    return new LLMGenerationResultDTO(
      "Exercice (Simulé): " + prompt.substring(0, Math.min(prompt.length(), 20)) + "...",
      "Voici l'énoncé détaillé généré par le LLM pour : " + prompt,
      "MEDIUM",
      "JAVA",
      "public int findSecondLargest(int[] nums) { /* Votre code ici */ }",
      "// Voici la solution exemple...",
      List.of(
        new LLMGenerationResultDTO.TestCaseDTO("new int[]{1, 2, 3}", "2", true),
        new LLMGenerationResultDTO.TestCaseDTO("new int[]{5, 5, 5}", "5", true),
        new LLMGenerationResultDTO.TestCaseDTO("new int[]{1, 5, 2, 4}", "4", false)
      )
    );
  }
}