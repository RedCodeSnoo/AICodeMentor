package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.config.JacksonConfig;
import fr.uge.aicodementor.dto.*;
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
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class ExerciseResourceTest {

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

  // Vérifie la suppression d'un exercice par son identifiant.
  @Test
  void shouldDeleteExerciseById() {
    var teacher = new User("prof_del_" + UUID.randomUUID() + "@u.fr", "J", "P", Role.TEACHER);
    userRepository.save(teacher);

    var exercise = new Exercise("To Delete", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    exerciseRepository.save(exercise);

    try (var response = target.path("/api/exercises/" + exercise.getId())
      .request()
      .delete()) {

      assertEquals(204, response.getStatus());
      assertTrue(exerciseRepository.findById(exercise.getId()).isEmpty());
    }
  }

  // Vérifie la récupération d'un exercice spécifique via l'API.
  @Test
  void shouldRetrieveExerciseById() {
    var teacher = new User("prof_get_" + UUID.randomUUID() + "@u.fr", "Get", "Man", Role.TEACHER);
    userRepository.save(teacher);
    var exercise = new Exercise("Get Me", "Desc", Difficulty.L2, Language.PYTHON, "def f():", "pass", teacher);
    exerciseRepository.save(exercise);

    try (var response = target.path("/api/exercises/" + exercise.getId())
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());
      var responseDto = response.readEntity(ExerciseResponseDTO.class);
      assertEquals("Get Me", responseDto.title());
    }
  }

  // Vérifie la mise à jour des informations d'un exercice.
  @Test
  void shouldUpdateExerciseContent() {
    var teacher = new User("prof_upd_" + UUID.randomUUID() + "@u.fr", "Up", "Date", Role.TEACHER);
    userRepository.save(teacher);
    var exercise = new Exercise("Old Title", "Old Desc", Difficulty.L1, Language.JAVA, "void f();", "{}", teacher);
    exerciseRepository.save(exercise);

    var updateDto = new UpdateExerciseDTO(
      "New Title", "New Desc", Difficulty.M1, Language.JAVA,
      "void g();", "{ return; }", true, null, null
    );

    try (var response = target.path("/api/exercises/" + exercise.getId())
      .request(MediaType.APPLICATION_JSON)
      .put(Entity.json(updateDto))) {

      assertEquals(200, response.getStatus());
      var responseDto = response.readEntity(ExerciseResponseDTO.class);
      assertEquals("New Title", responseDto.title());
    }
  }

  // Vérifie que l'on peut demander à l'IA de raffiner (améliorer) le titre d'un exercice.
  @Test
  void shouldRefineExerciseTitleViaAI() {
    var teacher = new User("prof_ai_" + UUID.randomUUID(), "AI", "Master", Role.TEACHER);
    userRepository.save(teacher);
    var exercise = new Exercise("Old Title", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);
    exerciseRepository.save(exercise);

    var refineDto = new RefineRequestDTO(
      "TITLE", exercise.getId(), "Make it better",
      "Old Title", null, null, null
    );

    try (var response = target.path("/api/exercises/" + exercise.getId() + "/refine")
      .request(MediaType.APPLICATION_JSON)
      .post(Entity.json(refineDto))) {

      assertEquals(200, response.getStatus());
      String jsonResponse = response.readEntity(String.class);
      // Le FakeLlamaClient renvoie toujours "Titre Modifié" pour les demandes de type TITLE
      assertTrue(jsonResponse.contains("Titre Modifié"));
    }
  }

  // Vérifie que l'on peut demander un indice à l'IA pour une réponse erronée.
  @Test
  void shouldGenerateHintForExercise() {
    var teacher = new User("prof_hint_" + UUID.randomUUID(), "H", "H", Role.TEACHER);
    userRepository.save(teacher);
    var student = new User("stud_hint_" + UUID.randomUUID(), "S", "S", Role.STUDENT);
    userRepository.save(student);

    var exercise = new Exercise("Exo Hint", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);
    exerciseRepository.save(exercise);

    var hintRequestDto = new HintRequestDTO(
      student.getId(), 1L, "bad code", "fail test", "Error"
    );

    try (var response = target.path("/api/exercises/" + exercise.getId() + "/hint")
      .request(MediaType.APPLICATION_JSON)
      .post(Entity.json(hintRequestDto))) {

      assertEquals(200, response.getStatus());
      String hintResponse = response.readEntity(String.class);
      assertNotNull(hintResponse);
      assertTrue(hintResponse.contains("Indice"));
    }
  }

  // Vérifie la récupération de la liste des IDs des exercices déjà résolus par un étudiant.
  @Test
  void shouldRetrieveSolvedExerciseIdsForStudent() {
    var teacher = new User("p_solved", "P", "S", Role.TEACHER);
    userRepository.save(teacher);
    var student = new User("s_solved", "S", "S", Role.STUDENT);
    userRepository.save(student);

    var exercise = new Exercise("Solved Exo", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    exercise.setPublished(true);
    exerciseRepository.save(exercise);

    var answer = new Answer("code", "SUCCESS", "Good", student, exercise);
    answerRepository.save(answer);

    try (var response = target.path("/api/exercises/user/" + student.getId() + "/solved")
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());
      var solvedIds = response.readEntity(new GenericType<List<Long>>() {});
      assertFalse(solvedIds.isEmpty());
      assertTrue(solvedIds.contains(exercise.getId()));
    }
  }

  // Vérifie le endpoint de streaming pour la génération d'exercice.
  @Test
  void shouldStreamExerciseGeneration() {
    var teacher = new User("prof_stream", "Stream", "Man", Role.TEACHER);
    userRepository.save(teacher);

    var promptDto = new CreateExercisePromptDTO(
      "Génère un exo sur les boucles",
      "L1",
      teacher.getId(),
      Language.JAVA
    );

    try (var response = target.path("/api/exercises/generate/stream")
      .request(MediaType.TEXT_PLAIN)
      .post(Entity.json(promptDto))) {

      assertEquals(200, response.getStatus());

      String streamOutput = response.readEntity(String.class);

      assertNotNull(streamOutput);
      assertTrue(streamOutput.contains(">>> CONNEXION"));
      assertTrue(streamOutput.contains("title")); // Le FakeLLM renvoie du JSON simulé
      assertTrue(streamOutput.contains("[STEP]DONE") || streamOutput.contains("}"));
    }
  }
}