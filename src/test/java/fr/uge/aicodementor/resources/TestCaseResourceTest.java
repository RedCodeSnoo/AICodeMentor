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

  @SuppressWarnings("CdiInjectionPointsInspection")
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

  @Test
  void testGetByExercise() {
    var prof = new User("prof_tc@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(prof);

    var exo = new Exercise("Exo Tests", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    var tc = new TestCase("assertEquals(2, sum(1,1));", 1, true, exo);
    testCaseRepository.save(tc);

    try (var response = target.path("/api/testcases/exercise/" + exo.getId())
            .request(MediaType.APPLICATION_JSON)
            .get()) {

      assertEquals(200, response.getStatus());

      var list = response.readEntity(new GenericType<List<TestCaseResponseDTO>>() {
      });

      assertFalse(list.isEmpty());
      assertEquals(1, list.size());
      assertEquals("assertEquals(2, sum(1,1));", list.getFirst().junitCode());
      assertTrue(list.getFirst().visible());
    }
  }

  @Test
  void testGetByExerciseNotFound() {
    try (var response = target.path("/api/testcases/exercise/999")
            .request(MediaType.APPLICATION_JSON)
            .get()) {

      assertEquals(404, response.getStatus());
    }
  }
}