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

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class StatsResourceTest {

  @SuppressWarnings("CdiInjectionPointsInspection")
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

  @Test
  void testGetStudentStats() {
    var prof = new User("prof_stats@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(prof);

    var exo = new Exercise("Calcul de Somme", "Desc", Difficulty.L1, Language.JAVA, "int s()", "return 0;", prof);
    exo.setPublished(true);
    exerciseRepository.save(exo);

    var student = new User("student_stats@u.fr", "Marc", "S", Role.STUDENT);
    userRepository.save(student);

    var answer1 = new Answer("code faussé", "ERROR", "Pas bon", student, exo);
    var answer2 = new Answer("int s() { return 1; }", "SUCCESS", "Gagné", student, exo);
    answerRepository.save(answer1);
    answerRepository.save(answer2);

    try (var response = target.path("/api/stats/student/" + student.getId())
            .request(MediaType.APPLICATION_JSON)
            .get()) {

      assertEquals(200, response.getStatus());
      var stats = response.readEntity(StudentStatsDTO.class);

      assertNotNull(stats);
      assertEquals(2, stats.totalSubmissions());
      assertEquals(1, stats.exercisesCompleted());
      assertEquals(1, stats.totalExercises());
      assertEquals(100.0, stats.completionRate());
      assertEquals(2.0, stats.averageAttempts());
      assertTrue(stats.currentStreak() >= 1);

      assertTrue(stats.successByLanguage().containsKey("JAVA"));
      assertTrue(stats.successByDifficulty().containsKey("L1"));
    }
  }

  @Test
  void testStatsEmptyUser() {
    var student = new User("empty@u.fr", "Empty", "User", Role.STUDENT);
    userRepository.save(student);

    try (var response = target.path("/api/stats/student/" + student.getId())
            .request(MediaType.APPLICATION_JSON)
            .get()) {

      assertEquals(200, response.getStatus());
      var stats = response.readEntity(StudentStatsDTO.class);

      assertEquals(0, stats.totalSubmissions());
      assertEquals(0, stats.exercisesCompleted());
      assertEquals(0.0, stats.completionRate());
      assertEquals(0.0, stats.averageAttempts());
      assertEquals(0, stats.currentStreak());
    }
  }
}