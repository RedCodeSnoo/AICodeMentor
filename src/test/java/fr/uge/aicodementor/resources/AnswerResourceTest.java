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

  // Vérifie que l'on peut soumettre une nouvelle réponse via l'API.
  @Test
  void shouldCreateAnswerSuccessfully() {
    var teacher = new User("prof_simple@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(teacher);

    var exercise = new Exercise("Sum Simple", "D", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);
    exerciseRepository.save(exercise);

    var student = new User("stud_simple@u.fr", "Marc", "S", Role.STUDENT);
    userRepository.save(student);

    var createDto = new CreateAnswerDTO(
      "code", "SUCCESS", "Good", student.getId(), exercise.getId()
    );

    try (var response = target.path("/api/answers")
      .request(MediaType.APPLICATION_JSON)
      .post(Entity.json(createDto))) {

      assertEquals(201, response.getStatus());
    }
  }

  // Vérifie la récupération de la dernière réponse soumise par un utilisateur pour un exercice.
  @Test
  void shouldRetrieveLastAnswerForUserAndExercise() {
    var teacher = new User("prof_get2@u.fr", "P", "X", Role.TEACHER);
    userRepository.save(teacher);

    var exercise = new Exercise("Exo Get2", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    exerciseRepository.save(exercise);

    var student = new User("stud_get2@u.fr", "S", "T", Role.STUDENT);
    userRepository.save(student);

    var answer = new Answer("code clean", "SUCCESS", "OK", student, exercise);
    answerRepository.save(answer);

    try (var response = target
      .path("/api/answers/last/user/" + student.getId() + "/exercise/" + exercise.getId())
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());
      var resultDto = response.readEntity(AnswerResponseDTO.class);
      assertEquals("code clean", resultDto.code());
    }
  }

  // Vérifie que l'API renvoie 404 si on cherche une réponse qui n'existe pas.
  @Test
  void shouldReturnNotFoundForUnknownAnswer() {
    try (var response = target.path("/api/answers/last/user/999/exercise/999")
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(404, response.getStatus());
    }
  }
}