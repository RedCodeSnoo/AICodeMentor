package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.config.JacksonConfig;
import fr.uge.aicodementor.dto.StudentStatsDTO;
import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import fr.uge.aicodementor.repository.AnswerRepository;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class StatsResourceTest {

  @Inject
  private WebTarget target;
  @Inject
  private UserRepository userRepository;
  @Inject
  private ExerciseRepository exerciseRepository;
  @Inject
  private AnswerRepository answerRepository;

  @BeforeEach
  void setup() {
    target.register(JacksonConfig.class);
  }

  // Vérifie que l'on peut récupérer les statistiques globales d'un étudiant.
  @Test
  void shouldRetrieveStudentStatistics() {
    var teacher = new User("prof_stats@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(teacher);
    var exercise = new Exercise("Exo", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);
    exercise.setPublished(true);
    exerciseRepository.save(exercise);

    var student = new User("student_stats@u.fr", "Marc", "S", Role.STUDENT);
    userRepository.save(student);

    answerRepository.save(new Answer("fail", "ERROR", "Bad", student, exercise));
    answerRepository.save(new Answer("success", "SUCCESS", "Good", student, exercise));

    try (var response = target.path("/api/stats/student/" + student.getId())
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());
      var statsDto = response.readEntity(StudentStatsDTO.class);
      assertEquals(100.0, statsDto.completionRate());
      assertEquals(1, statsDto.currentStreak()); // Aujourd'hui seulement = 1 jour
    }
  }

  // Vérifie le calcul des jours consécutifs (streak) en manipulant les dates via la réflexion.
  @Test
  void shouldCalculateStreakCorrectlyWithReflection() throws Exception {
    var teacher = new User("p_streak", "P", "T", Role.TEACHER);
    userRepository.save(teacher);
    var exercise = new Exercise("E", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    exerciseRepository.save(exercise);

    var student = new User("s_streak", "S", "S", Role.STUDENT);
    userRepository.save(student);

    // Réponse Aujourd'hui
    var ans1 = new Answer("code", "SUCCESS", "OK", student, exercise);
    answerRepository.save(ans1);

    // Réponse Hier (Streak = 2)
    var ans2 = new Answer("code", "SUCCESS", "OK", student, exercise);
    forceDate(ans2, LocalDateTime.now().minusDays(1));
    answerRepository.save(ans2);

    // Réponse Avant-Hier (Streak = 3)
    var ans3 = new Answer("code", "SUCCESS", "OK", student, exercise);
    forceDate(ans3, LocalDateTime.now().minusDays(2));
    answerRepository.save(ans3);

    // Réponse ancienne (Cassure de streak)
    var ans4 = new Answer("code", "SUCCESS", "OK", student, exercise);
    forceDate(ans4, LocalDateTime.now().minusDays(10));
    answerRepository.save(ans4);

    try (var response = target.path("/api/stats/student/" + student.getId())
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      var statsDto = response.readEntity(StudentStatsDTO.class);
      assertEquals(3, statsDto.currentStreak(), "Le streak devrait être de 3 jours consécutifs");
    }
  }

  // Utilitaire pour modifier la date privée d'une entité Answer
  private void forceDate(Answer answer, LocalDateTime date) throws Exception {
    Field field = Answer.class.getDeclaredField("answeredAt");
    field.setAccessible(true);
    field.set(answer, date);
  }
}