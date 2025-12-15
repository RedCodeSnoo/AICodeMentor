package fr.uge.aicodementor.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.uge.aicodementor.dto.*;
import fr.uge.aicodementor.entity.*;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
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
  public Response createExercise(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    var result = llmService.generateExercise(dto.prompt());
    return saveExerciseWithTransaction(dto.teacherId(), result);
  }

  @POST
  @Path("/{id}/verify")
  @Operation(summary = "Vérifie le code solution")
  public Response verifySolution(@PathParam("id") Long id, VerifyRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice introuvable"));

    var tempTests = createTempTestCases(dto.testCodes(), exercise);
    var result = testExecutionService.executeCode(dto.solutionCode(), tempTests);
    return Response.ok(result).build();
  }

  private List<TestCase> createTempTestCases(List<String> codes, Exercise exercise) {
    var list = new ArrayList<TestCase>();
    int order = 1;
    for (String code : codes) {
      list.add(new TestCase(code, order++, true, exercise));
    }
    return list;
  }

  @POST
  @Path("/{id}/hint")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(request);
    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercise not found"));

    var cachedHint = findCachedHint(id, request.userId(), request.testCaseId());
    if (cachedHint != null) return cachedHint;

    var newHint = llmService.generateHint(
      exercise.getDescription(), exercise.getSolutionCode(),
      request.studentCode(), request.failingTestCode(), request.errorMessage()
    );
    saveHintIfPossible(id, request.userId(), request.testCaseId(), newHint);
    return newHint;
  }

  private String findCachedHint(Long exId, Long userId, Long tcId) {
    return answerRepository.findLatestByExerciseAndUser(exId, userId)
      .flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcId)).findFirst())
      .filter(r -> r.getHint() != null && !r.getHint().equals("Pas d'indice.") && !r.getHint().isBlank())
      .map(AnswerResult::getHint)
      .orElse(null);
  }

  private void saveHintIfPossible(Long exId, Long userId, Long tcId, String hint) {
    answerRepository.findLatestByExerciseAndUser(exId, userId)
      .flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcId)).findFirst())
      .ifPresent(r -> answerRepository.saveHint(r.getId(), hint));
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public Response saveExerciseWithTransaction(Long teacherId, LLMGenerationResultDTO result) {
    var creator = userRepository.findById(teacherId).orElseThrow(() -> new NotFoundException("Professeur introuvable"));
    var newExercise = new Exercise(
      result.title(), result.description(), Difficulty.valueOf(result.difficulty()),
      Language.valueOf(result.language()), result.functionSignature(), result.solutionCode(), creator
    );
    saveConcepts(newExercise, result.concepts());
    var saved = exerciseRepository.save(newExercise);
    saveTestCases(saved, result.testCases());
    return Response.status(Response.Status.CREATED).entity(ExerciseResponseDTO.fromEntity(saved)).build();
  }

  @POST
  @Path("/{id}/refine")
  public Response refineExercise(@PathParam("id") Long id, RefineRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice introuvable"));
    String result = dispatchRefinement(ex, dto);

    ObjectNode jsonRes = mapper.createObjectNode();
    jsonRes.put("result", result);
    return Response.ok(jsonRes).build();
  }

  private String dispatchRefinement(Exercise ex, RefineRequestDTO dto) {
    return switch (dto.targetType()) {
      case "TITLE" -> handleRefineTitle(ex, dto);
      case "DESCRIPTION" -> handleRefineDescription(ex, dto);
      case "SIGNATURE" -> handleRefineSignature(ex, dto);
      case "SOLUTION" -> handleRefineSolution(ex, dto);
      case "TEST" -> handleRefineTest(ex, dto);
      default -> throw new BadRequestException("Type de modification inconnu");
    };
  }

  private String handleRefineTitle(Exercise ex, RefineRequestDTO dto) {
    var res = llmService.refineTitle(ex.getTitle(), dto.instruction());
    updateExerciseTitle(ex.getId(), res);
    return res;
  }

  private String handleRefineDescription(Exercise ex, RefineRequestDTO dto) {
    var res = llmService.refineDescription(ex.getDescription(), dto.instruction());
    updateExerciseDescription(ex.getId(), res);
    return res;
  }

  private String handleRefineSignature(Exercise ex, RefineRequestDTO dto) {
    var res = llmService.refineSignature(ex.getFunctionSignature(), dto.instruction());
    updateExerciseSignature(ex.getId(), res);
    return res;
  }

  private String handleRefineSolution(Exercise ex, RefineRequestDTO dto) {
    var content = (dto.currentContent() != null && !dto.currentContent().isBlank()) ? dto.currentContent() : ex.getSolutionCode();
    var res = llmService.refineSolution(content, ex.getFunctionSignature(), dto.instruction());
    updateExerciseSolution(ex.getId(), res);
    return res;
  }

  private String handleRefineTest(Exercise ex, RefineRequestDTO dto) {
    String code;
    if (dto.currentContent() != null && !dto.currentContent().isBlank()) {
      code = dto.currentContent();
    } else {
      if (dto.targetId() == null) throw new BadRequestException("ID test requis");
      code = testCaseRepository.findById(dto.targetId()).orElseThrow().getJunitCode();
    }
    var res = llmService.refineTest(code, ex.getDescription(), ex.getFunctionSignature(), ex.getDescription(), dto.instruction());
    if (dto.targetId() != null && dto.targetId() > 0) updateTestCaseCode(dto.targetId(), res);
    return res;
  }

  @Transactional
  public void updateExerciseTitle(Long id, String val) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(val, ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseSolution(Long id, String val) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), val);
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseSignature(Long id, String val) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), val, ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateExerciseDescription(Long id, String val) {
    var ex = exerciseRepository.findById(id).orElseThrow();
    ex.updateContent(ex.getTitle(), val, ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
    exerciseRepository.save(ex);
  }

  @Transactional
  public void updateTestCaseCode(Long id, String val) {
    testCaseRepository.updateJunitCode(id, val);
  }

  @GET
  public Response getAllExercises() {
    return Response.ok(exerciseRepository.findAll().stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id).map(ExerciseResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build()).orElse(Response.status(404).build());
  }

  @GET @Path("/teacher/{teacherId}")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    return Response.ok(exerciseRepository.findByTeacherId(teacherId).stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET @Path("/user/{userId}/solved")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    return Response.ok(answerRepository.findSolvedExerciseIdsByUser(userId)).build();
  }

  @PUT @Path("/{id}") @Transactional
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice introuvable"));
    ex.updateContent(dto.title(), dto.description(), dto.difficulty(), dto.language(), dto.functionSignature(), dto.solutionCode());
    ex.setPublished(dto.published());

    saveConcepts(ex, dto.concepts());
    testCaseRepository.delete(id);
    ex.clearTestCases();
    saveTestCasesFromDto(ex, dto.testCases());

    return Response.ok(ExerciseResponseDTO.fromEntity(ex)).build();
  }

  private void saveConcepts(Exercise ex, List<String> concepts) {
    ex.clearConcepts();
    for (var cName : concepts) {
      if (cName.isBlank()) continue;
      var c = conceptRepository.findByName(cName).orElseGet(() -> conceptRepository.save(new Concept(cName)));
      ex.addConcept(c);
    }
  }

  private void saveTestCases(Exercise ex, List<LLMGenerationResultDTO.TestCaseDTO> tests) {
    int order = 1;
    for (var tc : tests) {
      testCaseRepository.save(new TestCase(tc.junitCode(), order++, tc.visible(), ex));
    }
  }

  private void saveTestCasesFromDto(Exercise ex, List<UpdateExerciseDTO.TestCaseDTO> tests) {
    int order = 1;
    for (var tcDto : tests) {
      testCaseRepository.save(new TestCase(tcDto.junitCode(), order++, tcDto.visible(), ex));
    }
  }

  @DELETE @Path("/{id}") @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }
}