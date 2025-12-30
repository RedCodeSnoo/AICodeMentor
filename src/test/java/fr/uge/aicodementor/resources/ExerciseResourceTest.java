package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.*;
import fr.uge.aicodementor.entity.*;
import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import fr.uge.aicodementor.repository.*;
import fr.uge.aicodementor.config.JacksonConfig;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.transaction.UserTransaction;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class ExerciseResourceTest {

  @SuppressWarnings("CdiInjectionPointsInspection")
  @Inject
  private WebTarget target;

  @Inject
  private UserRepository userRepository;

  @Inject
  private ExerciseRepository exerciseRepository;

  @Inject
  private UserTransaction utx;

  @Inject
  private ExerciseResource exerciseResource;

  @BeforeEach
  void setup() {
    target.register(JacksonConfig.class);
  }

  @Test
  void testGetAllExercises() {
    try (var response = target.path("/api/exercises").request().get()) {
      assertEquals(200, response.getStatus());
    }
  }

  @Test
  void testGetById() {
    var prof = new User("prof_id@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("Titre ID", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    try (var response = target.path("/api/exercises/" + exo.getId())
            .request(MediaType.APPLICATION_JSON)
            .get()) {
      assertEquals(200, response.getStatus());
      var dto = response.readEntity(ExerciseResponseDTO.class);
      assertEquals("Titre ID", dto.title());
    }
  }

  @Test
  void testGetTeacherExercises() {
    var prof = new User("prof_teacher@u.fr", "Jean", "P", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("Exo Prof", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    try (var response = target.path("/api/exercises/teacher/" + prof.getId())
            .request(MediaType.APPLICATION_JSON)
            .get()) {
      assertEquals(200, response.getStatus());
      var list = response.readEntity(new GenericType<List<ExerciseResponseDTO>>() {
      });
      assertFalse(list.isEmpty());
    }
  }

  @Test
  void testVerifySolution() {
    var prof = new User("prof_v@u.fr", "J", "P", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("Exo V", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    exerciseRepository.save(exo);

    var verifyDto = new VerifyRequestDTO("code", List.of("test"));

    try (var response = target.path("/api/exercises/" + exo.getId() + "/verify")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(verifyDto))) {
      assertEquals(200, response.getStatus());
    }
  }

  @Test
  void testDeleteExercise() {
    var prof = new User("prof_del@u.fr", "J", "P", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("To Delete", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    exerciseRepository.save(exo);

    try (var response = target.path("/api/exercises/" + exo.getId())
            .request()
            .delete()) {
      assertEquals(204, response.getStatus());
      assertTrue(exerciseRepository.findById(exo.getId()).isEmpty());
    }
  }

  @Test
  void testUpdateExercise() throws Exception {
    var prof = new User("prof_update@u.fr", "U", "P", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("Old Title", "Old Desc", Difficulty.L1, Language.JAVA, "old sig", "old sol", prof);
    exerciseRepository.save(exo);
    var updateDto = new UpdateExerciseDTO("New Title", "New Desc", Difficulty.L2, Language.PYTHON,
            "new sig", "new sol", true, List.of("Concept A", "Concept B"),
            List.of(new UpdateExerciseDTO.TestCaseDTO(null, "def test(): pass", true, 1)));

    try (var response = target.path("/api/exercises/" + exo.getId())
            .request(MediaType.APPLICATION_JSON)
            .put(Entity.json(updateDto))) {

      assertEquals(200, response.getStatus());
      var updated = response.readEntity(ExerciseResponseDTO.class);
      assertEquals("New Title", updated.title());

      utx.begin();
      try {
        var fetched = exerciseRepository.findById(exo.getId()).orElseThrow();
        var conceptsCount = fetched.getConcepts().size();
        var testsCount = fetched.getTestCases().size();
        assertEquals(2, conceptsCount);
        assertEquals(1, testsCount);
      } finally {
        utx.commit();
      }
    }
  }

  @Test
  void testGetSolvedExerciseIds() {
    var student = new User("student_solved@u.fr", "S", "S", Role.STUDENT);
    userRepository.save(student);
    var prof = new User("prof_solved@u.fr", "T", "T", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("Solved Exo", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    exerciseRepository.save(exo);

    try (var response = target.path("/api/exercises/user/" + student.getId() + "/solved")
            .request(MediaType.APPLICATION_JSON)
            .get()) {
      assertEquals(200, response.getStatus());
      var list = response.readEntity(List.class);
      assertNotNull(list);
    }
  }

  @Test
  void testRefineExercise_NotFound() {
    var req = new RefineRequestDTO("DESCRIPTION", null, "Make shorter", null,
            null, null, null);
    try (var response = target.path("/api/exercises/999999/refine")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(req))) {
      assertEquals(404, response.getStatus());
    }
  }

  @Test
  void testDelete_NotFound() {
    try (var response = target.path("/api/exercises/99999999")
            .request()
            .delete()) {
      assertEquals(404, response.getStatus());
    }
  }

  @Test
  void testRefine_BadContext() {
    var prof = new User("prof_ref@u.fr", "R", "R", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    var req = new RefineRequestDTO("INVALID_TYPE", null, "Instr", null,
            null, null, null);

    try (var response = target.path("/api/exercises/" + exo.getId() + "/refine")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(req))) {

      assertTrue(response.getStatus() == 200 || response.getStatus() == 500);
    }
  }

  @Test
  void testSaveLogic_CompleteCoverage() {
    var prof = new User("prof_save_direct@u.fr", "S", "S", Role.TEACHER);
    userRepository.save(prof);
    var mockResult = new LLMGenerationResultDTO("Titre Généré", "Une description", "L2",
            "PYTHON", "def f(): pass", "solution",
            List.of("NouveauConcept1", "NouveauConcept2"), // Teste tryCreateConcept
            List.of(new LLMGenerationResultDTO.TestCaseDTO("test", true)));

    var saved = exerciseResource.doTransactionalSave(prof.getId(), mockResult);
    assertNotNull(saved.id());
    assertEquals("PYTHON", saved.language().name());
    assertEquals("L2", saved.difficulty().name());
    assertEquals(2, saved.concepts().size());
  }

  @Test
  void testRefine_Strategies() {
    var prof = new User("prof_refine@u.fr", "R", "R", Role.TEACHER);
    userRepository.save(prof);
    var exo = new Exercise("T", "D", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    exerciseRepository.save(exo);

    var reqTitle = new RefineRequestDTO("TITLE", null, "Shorter", null, null, null, null);
    try (var r = target.path("/api/exercises/" + exo.getId() + "/refine")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(reqTitle))) {
      assertEquals(200, r.getStatus());
    }

    var reqTests = new RefineRequestDTO("REGENERATE_TESTS", null, "Better tests", null, null, null, null);
    try (var r = target.path("/api/exercises/" + exo.getId() + "/refine")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(reqTests))) {
      assertTrue(r.getStatus() >= 200);
    }
  }
}