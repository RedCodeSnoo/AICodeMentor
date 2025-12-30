package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.config.JacksonConfig;
import fr.uge.aicodementor.dto.AnswerResponseDTO;
import fr.uge.aicodementor.dto.CreateAnswerDTO;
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
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@HelidonTest
public class AnswerResourceTest {

  // intellij detecte un warning mais helidon se charge de fournir les bonnes choses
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
  void setup() { // pour obtenir la bonne heure
    target.register(JacksonConfig.class);
  }

  @Test
  void testCreateMethod() {
    var prof = new User("prof_simple@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(prof);

    var exo = new Exercise("Sum Simple", "D", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    var student = new User("stud_simple@u.fr", "Marc", "S", Role.STUDENT);
    userRepository.save(student);

    var dto = new CreateAnswerDTO(
            "code", "SUCCESS", "Good", student.getId(), exo.getId()
    );

    var response = target.path("/api/answers")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(dto));

    assertEquals(201, response.getStatus());
  }

  @Test
  void testGetLastAnswerMethod() {
    var prof = new User("prof_get2@u.fr", "P", "X", Role.TEACHER);
    userRepository.save(prof);

    var exo = new Exercise("Exo Get2", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    exerciseRepository.save(exo);

    var student = new User("stud_get2@u.fr", "S", "T", Role.STUDENT);
    userRepository.save(student);

    var answer = new Answer("code clean", "SUCCESS", "OK", student, exo);
    answerRepository.save(answer);

    var response = target
            .path("/api/answers/last/user/" + student.getId() + "/exercise/" + exo.getId())
            .request(MediaType.APPLICATION_JSON)
            .get();

    assertEquals(200, response.getStatus());
    var result = response.readEntity(AnswerResponseDTO.class);
    assertEquals("code clean", result.code());
  }

  @Test
  void testMethodsNotFound() {
    var response = target.path("/api/answers/last/user/999/exercise/999")
            .request(MediaType.APPLICATION_JSON)
            .get();
    assertEquals(404, response.getStatus());
  }
}