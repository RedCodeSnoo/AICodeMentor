package fr.uge.aicodementor.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.CreateExercisePromptDTO;
import fr.uge.aicodementor.dto.ExerciseResponseDTO;
import fr.uge.aicodementor.dto.HintRequestDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.RefineRequestDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.UpdateExerciseDTO;
import fr.uge.aicodementor.dto.VerifyRequestDTO;
import fr.uge.aicodementor.entity.Concept;
import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.repository.*;
import fr.uge.aicodementor.service.LLMService;
import fr.uge.aicodementor.service.TestExecutionService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ExerciseResource {

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private UserRepository userRepository;
  @Inject private LLMService llmService;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private ConceptRepository conceptRepository;
  @Inject private TestExecutionService testExecutionService;
  @Inject private AnswerRepository answerRepository;

  private final ObjectMapper mapper = new ObjectMapper();

  @POST
  @Operation(summary = "Génère un exercice via LLM")
  public Response createExercise(@RequestBody CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    try {
      var result = llmService.generateExercise(dto.prompt());
      return saveExerciseWithTransaction(dto.teacherId(), result);
    } catch (Exception e) {
      return Response.status(500).entity("{\"message\":\"Erreur: " + e.getMessage() + "\"}").build();
    }
  }

  @POST
  @Path("/{id}/verify")
  @Operation(summary = "Vérifie le code solution")
  public Response verifySolution(@PathParam("id") Long id, @RequestBody VerifyRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);

    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice introuvable avec l'ID: " + id));

    try {
      List<TestCase> tempTests = new ArrayList<>();
      int order = 1;
      for (String testCode : dto.testCodes()) {
        TestCase tc = new TestCase(testCode, order++, true, exercise);
        tempTests.add(tc);
      }
      var result = testExecutionService.executeCode(dto.solutionCode(), tempTests);
      return Response.ok(result).build();

    } catch (Exception e) {
      String cleanMsg = e.getMessage() != null ? e.getMessage().replace("java.lang.RuntimeException: ", "") : "Erreur inconnue";
      var errorResult = new SubmissionResultDTO(false, "ERROR", cleanMsg, List.of());
      return Response.ok(errorResult).build();
    }
  }

  @POST
  @Path("/{id}/hint")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(request);

    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercise not found"));

    var answerOpt = answerRepository.findLatestByExerciseAndUser(id, request.userId());
    Long resultIdToUpdate = null;

    if (answerOpt.isPresent()) {
      var answer = answerOpt.get();

      var targetResultOpt = answer.getResults().stream()
        .filter(res -> res.getTestCase().getId().equals(request.testCaseId()))
        .findFirst();

      if (targetResultOpt.isPresent()) {
        var answerResult = targetResultOpt.get();
        resultIdToUpdate = answerResult.getId(); // On garde l'ID

        // Optimisation : Si l'indice existe déjà, on le renvoie direct (pas d'appel IA)
        if (answerResult.getHint() != null
          && !answerResult.getHint().equals("Pas d'indice.")
          && !answerResult.getHint().isEmpty()) {
          return answerResult.getHint();
        }
      }
    }

    var newHint = llmService.generateHint(
      exercise.getDescription(),
      exercise.getSolutionCode(),
      request.studentCode(),
      request.failingTestCode(),
      request.errorMessage()
    );

    if (resultIdToUpdate != null) {
      answerRepository.saveHint(resultIdToUpdate, newHint);
    }

    return newHint;
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public Response saveExerciseWithTransaction(Long teacherId, LLMGenerationResultDTO result) {
    Objects.requireNonNull(teacherId);
    Objects.requireNonNull(result);
    var creator = userRepository.findById(teacherId).orElseThrow();
    var newExercise = new Exercise(
      result.title(), result.description(), Difficulty.valueOf(result.difficulty()),
      Language.valueOf(result.language()), result.functionSignature(), result.solutionCode(), creator
    );

    for (var cName : result.concepts()) {
      var safeName = cName.trim();
      if (safeName.isBlank()) continue;
      var c = conceptRepository.findByName(safeName)
        .orElseGet(() -> conceptRepository.save(new Concept(safeName)));
      newExercise.addConcept(c);
    }

    var saved = exerciseRepository.save(newExercise);
    var order = 1;
    for (var tc : result.testCases()) {
      testCaseRepository.save(new TestCase(tc.junitCode(), order++, tc.visible(), saved));
    }
    return Response.status(Response.Status.CREATED).entity(ExerciseResponseDTO.fromEntity(saved)).build();
  }

  @POST
  @Path("/{id}/refine")
  public Response refineExercise(@PathParam("id") Long id, @RequestBody RefineRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    try {
      var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice introuvable"));
      String result = null;

      switch (dto.targetType()) {
        case "TITLE" -> {
          result = llmService.refineTitle(ex.getTitle(), dto.instruction());
          updateExerciseTitle(id, result);
        }
        case "DESCRIPTION" -> {
          result = llmService.refineDescription(ex.getDescription(), dto.instruction());
          updateExerciseDescription(id, result);
        }
        case "SIGNATURE" -> {
          result = llmService.refineSignature(ex.getFunctionSignature(), dto.instruction());
          updateExerciseSignature(id, result);
        }
        case "SOLUTION" -> {
          var currentCode = (dto.currentContent() != null && !dto.currentContent().isBlank()) ? dto.currentContent() : ex.getSolutionCode();
          result = llmService.refineSolution(currentCode, ex.getFunctionSignature(), dto.instruction());
          updateExerciseSolution(id, result);
        }
        case "TEST" -> {
          String codeToRefine;
          var isNewTest = false;
          if (dto.currentContent() != null && !dto.currentContent().isBlank()) {
            codeToRefine = dto.currentContent();
            if (dto.targetId() == null || dto.targetId() <= 0) isNewTest = true;
          } else {
            if (dto.targetId() == null) return Response.status(400).entity("ID test requis").build();
            var tc = testCaseRepository.findById(dto.targetId()).orElseThrow();
            codeToRefine = tc.getJunitCode();
          }
          result = llmService.refineTest(codeToRefine, ex.getDescription(), ex.getFunctionSignature(), ex.getDescription(), dto.instruction());
          if (!isNewTest) {
            updateTestCaseCode(dto.targetId(), result);
          }
        }
      }
      var jsonRes = mapper.createObjectNode();
      jsonRes.put("result", result);
      return Response.ok(jsonRes).build();
    } catch (Exception e) {
      return Response.status(500).entity("{\"message\":\"" + e.getMessage() + "\"}").build();
    }
  }

  @Transactional
  public void updateExerciseTitle(Long id, String newTitle) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(newTitle, ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseSolution(Long id, String newSolution) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), newSolution);
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseSignature(Long id, String newSignature) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), newSignature, ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseDescription(Long id, String newDesc) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), newDesc, ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateTestCaseCode(Long testId, String newCode) {
    testCaseRepository.updateJunitCode(testId, newCode);
  }

  @GET
  public Response getAllExercises() {
    var dtos = exerciseRepository.findAll().stream()
      .map(ExerciseResponseDTO::fromEntity)
      .collect(Collectors.toList());
    return Response.ok(dtos).build();
  }

  @GET @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id)
      .map(ExerciseResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElse(Response.status(404).build());
  }

  @GET @Path("/teacher/{teacherId}")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    var dtos = exerciseRepository.findByTeacherId(teacherId).stream()
      .map(ExerciseResponseDTO::fromEntity)
      .collect(Collectors.toList());
    return Response.ok(dtos).build();
  }

  @GET
  @Path("/user/{userId}/solved")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    var solvedIds = answerRepository.findSolvedExerciseIdsByUser(userId);
    return Response.ok(solvedIds).build();
  }

  @PUT @Path("/{id}") @Transactional
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    var exercise = exerciseRepository.findById(id).orElseThrow();
    exercise.updateContent(dto.title(), dto.description(), dto.difficulty(), dto.language(), dto.functionSignature(), dto.solutionCode());
    exercise.setPublished(dto.published());
    exercise.clearConcepts();
    for (var cName : dto.concepts()) {
      if (cName.isBlank()) continue;
      var c = conceptRepository.findByName(cName).orElseGet(() -> conceptRepository.save(new Concept(cName)));
      exercise.addConcept(c);
    }
    testCaseRepository.delete(id);
    exercise.clearTestCases();
    int order = 1;
    for (var tcDto : dto.testCases()) {
      testCaseRepository.save(new TestCase(tcDto.junitCode(), order++, tcDto.visible(), exercise));
    }
    return Response.ok(ExerciseResponseDTO.fromEntity(exercise)).build();
  }

  @DELETE @Path("/{id}") @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }
}