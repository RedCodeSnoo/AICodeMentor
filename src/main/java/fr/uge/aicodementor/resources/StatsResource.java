package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.StudentStatsDTO;
import fr.uge.aicodementor.repository.AnswerRepository;
import fr.uge.aicodementor.repository.ExerciseRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Path("/stats")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
public class StatsResource {
  private static final Logger logger = LoggerFactory.getLogger(StatsResource.class);

  @Inject private AnswerRepository answerRepository;
  @Inject private ExerciseRepository exerciseRepository;

  @GET
  @Path("/student/{userId}")
  public Response getStudentStats(@PathParam("userId") Long userId) {
    Objects.requireNonNull(userId);
    logger.info("Calcul des statistiques pour l'utilisateur ID: {}", userId);
    var completed = answerRepository.countDistinctExercisesSolvedByUser(userId);
    var totalPub = exerciseRepository.countPublishedExercises();

    var stats = new StudentStatsDTO(
      answerRepository.countByUserId(userId),
      completed,
      totalPub,
      computeCompletionRate(completed, totalPub),
      computeAvgAttempts(userId, completed),
      computeCurrentStreak(userId),
      answerRepository.countHintsUsedByUser(userId),
      answerRepository.countSolvedByDifficulty(userId),
      answerRepository.countSolvedByLanguage(userId)
    );
    logger.info("Statistiques generees pour l'utilisateur ID: {} ({} exercices resolus)", userId, completed);
    return Response.ok(stats).build();
  }

  private double computeCompletionRate(long completed, long total) {
    if (total == 0) return 0.0;
    return Math.round(((double) completed / total * 100) * 10.0) / 10.0;
  }

  private double computeAvgAttempts(Long userId, long completed) {
    logger.debug("Calcul de la serie d'activite (streak) pour l'ID: {}", userId);
    if (completed == 0) return 0.0;
    var totalAttempts = answerRepository.countTotalAttemptsForSolvedExercises(userId);
    return Math.round(((double) totalAttempts / completed) * 10.0) / 10.0;
  }

  private int computeCurrentStreak(Long userId) {
    var dates = answerRepository.findActivityDates(userId);
    if (dates.isEmpty()) return 0;

    var today = LocalDate.now();
    var lastActivity = dates.getFirst().toLocalDate();

    if (!lastActivity.equals(today) && !lastActivity.equals(today.minusDays(1))) {
      return 0;
    }
    return countConsecutiveDays(dates);
  }

  private int countConsecutiveDays(List<java.sql.Date> dates) {
    var streak = 1;
    for (var i = 0; i < dates.size() - 1; i++) {
      var d1 = dates.get(i).toLocalDate();
      var d2 = dates.get(i + 1).toLocalDate();
      if (d1.minusDays(1).equals(d2)) {
        streak++;
      } else {
        break;
      }
    }
    return streak;
  }
}