package fr.uge.aicodementor.resource;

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

@Path("/api/stats")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class StatsResource {

  @Inject private AnswerRepository answerRepository;
  @Inject private ExerciseRepository exerciseRepository;

  @GET
  @Path("/student/{userId}")
  public Response getStudentStats(@PathParam("userId") Long userId) {

    // Appel des méthodes manuelles que nous venons de créer
    var totalSubmissions = answerRepository.countByUserId(userId);
    var exercisesCompleted = answerRepository.countDistinctExercisesSolvedByUser(userId);

    var totalExercises = exerciseRepository.countPublishedExercises();

    var completionRate = totalExercises > 0
      ? (double) exercisesCompleted / totalExercises * 100
      : 0.0;

    var byDifficulty = answerRepository.countSolvedByDifficulty(userId);
    var byLanguage = answerRepository.countSolvedByLanguage(userId);

    var avgAttempts = 0.0;
    if (exercisesCompleted > 0) {
      var totalAttemptsForSolved = answerRepository.countTotalAttemptsForSolvedExercises(userId);
      // On arrondit à 1 chiffre après la virgule
      avgAttempts = (double) totalAttemptsForSolved / exercisesCompleted;
      avgAttempts = Math.round(avgAttempts * 10.0) / 10.0;
    }

    var activityDates = answerRepository.findActivityDates(userId);
    var currentStreak = 0;

    if (!activityDates.isEmpty()) {
      java.time.LocalDate today = java.time.LocalDate.now();
      java.time.LocalDate lastDate = activityDates.get(0).toLocalDate();

      // Si la dernière activité date d'hier ou d'aujourd'hui, la série est active
      if (lastDate.equals(today) || lastDate.equals(today.minusDays(1))) {
        currentStreak = 1;
        for (var i = 0; i < activityDates.size() - 1; i++) {
          java.time.LocalDate d1 = activityDates.get(i).toLocalDate();
          java.time.LocalDate d2 = activityDates.get(i+1).toLocalDate();

          // Si c'est le jour d'avant, on incrémente
          if (d1.minusDays(1).equals(d2)) {
            currentStreak++;
          } else {
            break; // Série brisée
          }
        }
      }
    }

    var totalHints = answerRepository.countHintsUsedByUser(userId);

    var stats = new StudentStatsDTO(
      totalSubmissions,
      exercisesCompleted,
      totalExercises,
      Math.round(completionRate * 10.0) / 10.0,
      avgAttempts,
      currentStreak,
      totalHints,
      byDifficulty,
      byLanguage
    );

    return Response.ok(stats).build();
  }
}