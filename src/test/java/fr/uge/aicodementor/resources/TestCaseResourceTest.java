package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.config.JacksonConfig;
import fr.uge.aicodementor.dto.TestCaseResponseDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class TestCaseResourceTest {

  @Inject
  private WebTarget target;
  @Inject
  private UserRepository userRepository;
  @Inject
  private ExerciseRepository exerciseRepository;
  @Inject
  private TestCaseRepository testCaseRepository;

  @BeforeEach
  void setup() {
    target.register(JacksonConfig.class);
  }

  // Vérifie la récupération de tous les cas de test associés à un exercice donné.
  @Test
  void shouldRetrieveTestCasesForExercise() {
    var teacher = new User("prof_tc@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(teacher);

    var exercise = new Exercise("Exo Tests", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);
    exerciseRepository.save(exercise);

    var testCase = new TestCase("assertEquals(2, sum(1,1));", 1, true, exercise);
    testCaseRepository.save(testCase);

    try (var response = target.path("/api/testcases/exercise/" + exercise.getId())
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());

      var testCases = response.readEntity(new GenericType<List<TestCaseResponseDTO>>() {});

      assertFalse(testCases.isEmpty());
      assertEquals(1, testCases.size());
      assertEquals("assertEquals(2, sum(1,1));", testCases.getFirst().junitCode());
      assertTrue(testCases.getFirst().visible());
    }
  }

  // Vérifie que l'API renvoie 404 si l'exercice demandé n'existe pas.
  @Test
  void shouldReturnNotFoundWhenExerciseDoesNotExist() {
    try (var response = target.path("/api/testcases/exercise/999")
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(404, response.getStatus());
    }
  }
}