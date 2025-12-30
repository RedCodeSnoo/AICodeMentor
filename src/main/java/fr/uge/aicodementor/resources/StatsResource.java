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
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@Path("/stats")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Tag(name = "Statistics", description = "Statistiques et progression des étudiants")
// Justification: Classe injectée via CDI et utilisée par le framework JAX-RS
@SuppressWarnings("unused")
public class StatsResource {

  private static final Logger logger = LoggerFactory.getLogger(StatsResource.class);

  @Inject
  private AnswerRepository answerRepository;
  @Inject
  private ExerciseRepository exerciseRepository;

  @GET
  @Path("/student/{userId}")
  @Operation(summary = "Récupère les statistiques détaillées d'un étudiant")
  @APIResponse(responseCode = "200", description = "Statistiques récupérées", content = @Content(schema = @Schema(implementation = StudentStatsDTO.class)))
  public Response getStudentStats(@PathParam("userId") Long userId) {
    Objects.requireNonNull(userId);
    logger.info("Calcul des statistiques pour l'utilisateur ID: {}", userId);
    var completedExercisesCount = answerRepository.countDistinctExercisesSolvedByUser(userId);
    var totalPublishedExercises = exerciseRepository.countPublishedExercises();
    var statsDTO = assembleStatsDTO(userId, completedExercisesCount, totalPublishedExercises);
    logger.info("Statistiques générées pour l'utilisateur ID: {} ({} exercices résolus)", userId, completedExercisesCount);
    return Response.ok(statsDTO).build();
  }

  // --- Private Helpers ---

  private StudentStatsDTO assembleStatsDTO(Long userId, long completed, long total) {
    return new StudentStatsDTO(
            answerRepository.countByUserId(userId),
            completed,
            total,
            computeCompletionRate(completed, total),
            computeAverageAttempts(userId, completed),
            computeCurrentStreak(userId),
            answerRepository.countHintsUsedByUser(userId),
            answerRepository.countSolvedByDifficulty(userId),
            answerRepository.countSolvedByLanguage(userId)
    );
  }

  private double computeCompletionRate(long completed, long total) {
    if (total == 0) return 0.0;
    return Math.round(((double) completed / total * 100) * 10.0) / 10.0;
  }

  private double computeAverageAttempts(Long userId, long completed) {
    logger.debug("Calcul de la moyenne d'essais pour l'ID: {}", userId);
    if (completed == 0) return 0.0;
    var totalAttempts = answerRepository.countTotalAttemptsForSolvedExercises(userId);
    return Math.round(((double) totalAttempts / completed) * 10.0) / 10.0;
  }

  private int computeCurrentStreak(Long userId) {
    var activityDates = answerRepository.findActivityDates(userId);
    if (activityDates.isEmpty()) return 0;
    var today = LocalDate.now();
    var lastActivityDate = activityDates.getFirst().toLocalDate();
    if (!lastActivityDate.equals(today) && !lastActivityDate.equals(today.minusDays(1))) {
      return 0;
    }
    return countConsecutiveDays(activityDates);
  }

  private int countConsecutiveDays(List<Date> dates) {
    var streak = 1;
    for (var i = 0; i < dates.size() - 1; i++) {
      var currentDate = dates.get(i).toLocalDate();
      var previousDate = dates.get(i + 1).toLocalDate();
      if (currentDate.minusDays(1).equals(previousDate)) {
        streak++;
      } else {
        break;
      }
    }
    return streak;
  }
}