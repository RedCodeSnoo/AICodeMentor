package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateExercisePromptDTO;
import fr.uge.aicodementor.dto.HintRequestDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.UpdateExerciseDTO;
import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.LLMService;
import fr.uge.aicodementor.service.LocalLLMService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.List;
import java.util.stream.Collectors;

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ExerciseResource {

  @Inject
  private ExerciseRepository exerciseRepository;

  @Inject
  private UserRepository userRepository;

  @Inject
  private LLMService llmService;

  @Inject
  private TestCaseRepository testCaseRepository;

  @POST
  @Operation(summary = "Génère un exercice via LLM", description = "Crée un exercice complet (brouillon).")
  public Response createExercise(@RequestBody CreateExercisePromptDTO dto) {
    try {
      System.out.println("📝 Génération pour user " + dto.teacherId() + " : " + dto.prompt());
      var result = llmService.generateExercise(dto.prompt());
      return saveExerciseWithTransaction(dto.teacherId(), result);
    } catch (Exception e) {
      return Response.status(500).entity("{\"message\":\"Erreur: " + e.getMessage() + "\"}").build();
    }
  }

  @POST
  @Path("/{id}/hint")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Exercise exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercise not found"));

    return llmService.generateHint(
      exercise.getDescription(),
      request.studentCode(),
      request.failingTestCode(),
      request.errorMessage()
    );
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public Response saveExerciseWithTransaction(Long teacherId, LLMGenerationResultDTO result) {
    var creator = userRepository.findById(teacherId).orElseThrow();
    var newExercise = new Exercise(
      result.title(), result.description(), Difficulty.valueOf(result.difficulty()),
      Language.valueOf(result.language()), result.functionSignature(), result.solutionCode(), creator
    );
    // Par défaut, non publié (voir constructeur Exercise)
    var saved = exerciseRepository.save(newExercise);

    int order = 1;
    for (var tc : result.testCases()) {
      testCaseRepository.save(new TestCase(tc.junitCode(), order++, tc.visible(), saved));
    }
    return Response.status(Response.Status.CREATED).entity(saved).build();
  }

  @GET
  @Operation(summary = "Lister tous les exercices")
  public Response getAllExercises() {
    return Response.ok(exerciseRepository.findAll()).build();
  }

  @GET
  @Path("/{id}")
  public Response getExerciseById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id)
      .map(e -> Response.ok(e).build())
      .orElse(Response.status(Response.Status.NOT_FOUND)
        .entity("{\"message\":\"Non trouvé\"}")
        .build());
  }

  @GET
  @Path("/teacher/{teacherId}")
  @Operation(summary = "Exercices d'un enseignant", description = "Filtre les exercices par créateur.")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    if (teacherId == null) {
      return Response.status(Response.Status.BAD_REQUEST).build();
    }
    List<Exercise> exercises = exerciseRepository.findAll().stream()
      .filter(ex -> ex.getCreatedBy() != null)
      .filter(ex -> java.util.Objects.equals(ex.getCreatedBy().getId(), teacherId))
      .collect(Collectors.toList());
    return Response.ok(exercises).build();
  }

  @PUT
  @Path("/{id}")
  @Transactional
  @Operation(summary = "Modifier un exercice", description = "Met à jour l'exercice et ses tests JUnit.")
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    Exercise exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice non trouvé"));
    exercise.updateContent(
      dto.title(), dto.description(), dto.difficulty(),
      dto.language(), dto.functionSignature(), dto.solutionCode()
    );
    exercise.setPublished(dto.published());
    exercise.clearTestCases();
    int order = 1;
    for (var tcDto : dto.testCases()) {
      TestCase tc = new TestCase(
        tcDto.junitCode(),
        order++,
        tcDto.visible(),
        exercise
      );
      testCaseRepository.save(tc);
    }
    return Response.ok(exercise).build();
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }
}