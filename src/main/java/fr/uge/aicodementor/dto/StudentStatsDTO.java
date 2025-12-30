package fr.uge.aicodementor.dto;

import java.util.Map;

public record StudentStatsDTO(
        long totalSubmissions,
        long exercisesCompleted,
        long totalExercises,
        double completionRate,
        double averageAttempts,
        int currentStreak,
        long totalHints,
        Map<String, Long> successByDifficulty,
        Map<String, Long> successByLanguage
) {

  public StudentStatsDTO {
    successByDifficulty = successByDifficulty != null ? Map.copyOf(successByDifficulty) : Map.of();
    successByLanguage = successByLanguage != null ? Map.copyOf(successByLanguage) : Map.of();
  }
}