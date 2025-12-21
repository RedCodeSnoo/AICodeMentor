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
import jakarta.ws.rs.core.StreamingOutput;
import org.eclipse.microprofile.openapi.annotations.Operation;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Path("/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused")
public class ExerciseResource {

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private UserRepository userRepository;
  @Inject private LLMService llmService;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private ConceptRepository conceptRepository;
  @Inject private TestExecutionService testExecutionService;
  @Inject private AnswerRepository answerRepository;

  private final ObjectMapper mapper = new ObjectMapper();
  private static final Logger logger = LoggerFactory.getLogger(ExerciseResource.class);

  @POST
  @Operation(summary = "Génère un exercice via LLM")
  public Response createExercise(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Lancement de la generation complete pour le prompt: {}", dto.prompt());
    var result = llmService.generateExercise(dto.prompt());
    return saveExerciseWithTransaction(dto.teacherId(), result);
  }

  @POST
  @Path("/{id}/verify")
  @Operation(summary = "Vérifie le code solution")
  public Response verifySolution(@PathParam("id") Long id, VerifyRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    logger.info("Verification manuelle de la solution pour l'exercice ID: {}", id);
    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice introuvable"));

    var tempTests = createTempTestCases(dto.testCodes(), exercise);
    var result = testExecutionService.executeCode(dto.solutionCode(), tempTests);
    return Response.ok(result).build();
  }

  private List<TestCase> createTempTestCases(List<String> codes, Exercise exercise) {
    var list = new ArrayList<TestCase>();
    var order = 1;
    for (var code : codes) {
      list.add(new TestCase(code, order++, true, exercise));
    }
    return list;
  }

  @POST
  @Path("/{id}/hint")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(request);
    logger.info("Demande d'indice pour l'exercice ID: {} par l'utilisateur: {}", id, request.userId());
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
    Objects.requireNonNull(teacherId);
    Objects.requireNonNull(result);
    logger.info("Sauvegarde de l'exercice en base : {}", result.title());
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
  @Path("/generate/stream")
  @Produces(MediaType.TEXT_PLAIN)
  @Consumes(MediaType.APPLICATION_JSON)
  public Response generateExerciseStream(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Demarrage du flux de generation pour le prof ID: {}", dto.teacherId());
    StreamingOutput stream = output -> {
      try (var writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
        writeToStream(output, ">>> CONNEXION ÉTABLIE\n" + " ".repeat(8192));

        var jsonBuf = new StringBuilder();
        var solBuf = new StringBuilder();
        var testBuf = new StringBuilder();

        executeStep(output, "SKELETON", token -> llmService.streamSkeleton(dto.prompt(), token), jsonBuf);
        executeStep(output, "SOLUTION", token -> llmService.streamSolution(jsonBuf.toString(), token), solBuf);
        executeStep(output, "TEST", token -> llmService.streamTests(jsonBuf.toString(), token), testBuf);

        var finalResult = llmService.assembleResult(jsonBuf.toString(), solBuf.toString(), testBuf.toString());

        try (var resp = saveExerciseWithTransaction(dto.teacherId(), finalResult)) {
          var dtoResult = (ExerciseResponseDTO) resp.getEntity();
          var newId = dtoResult.id();
          writeToStream(output, "\n[STEP]DONE:" + newId + "\n");
        }
      }
    };
    return Response.ok(stream).build();
  }

  private void executeStep(OutputStream os, String label, Consumer<Consumer<String>> llmCall, StringBuilder buffer) {
    writeToStream(os, "\n\n>>> GÉNÉRATION " + label + "...\n");
    llmCall.accept(token -> {
      writeToStream(os, token);
      buffer.append(token);
    });
  }

  private void writeToStream(OutputStream os, String data) {
    try {
      os.write(data.getBytes(StandardCharsets.UTF_8));
      os.flush(); // Crucial pour le streaming temps réel
    } catch (IOException e) {
      throw new UncheckedIOException("Erreur lors de l'écriture dans le flux", e);
    }
  }


  @POST
  @Path("/{id}/refine")
  @Transactional
  public Response refineExercise(@PathParam("id") Long id, RefineRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    logger.info("Demande de raffinement IA pour l'exercice ID: {} (Cible: {})", id, dto.targetType());

    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice introuvable"));

    var existingTests = ex.getTestCases().stream()
      .map(TestCase::getJunitCode)
      .collect(Collectors.toList());

    var context = new LLMService.ExerciseContext(
      ex.getDescription(),
      ex.getFunctionSignature(),
      ex.getSolutionCode(),
      existingTests
    );

    var contentToRefine = dto.currentContent();
    if (contentToRefine == null || contentToRefine.isBlank()) {
      if ("TEST".equals(dto.targetType())) {
        if (dto.targetId() != null && dto.targetId() > 0) {
          contentToRefine = testCaseRepository.findById(dto.targetId())
            .map(TestCase::getJunitCode)
            .orElse("");
        }
      } else {
        contentToRefine = resolveCurrentContent(ex, dto.targetType());
      }
    }

    var result = llmService.modifyExercise(dto.targetType(), dto.instruction(), contentToRefine, context);

    var jsonRes = mapper.createObjectNode();
    jsonRes.put("result", result);
    return Response.ok(jsonRes).build();
  }

  private String resolveCurrentContent(Exercise ex, String targetType) {
    return switch (targetType) {
      case "TITLE" -> ex.getTitle();
      case "DESCRIPTION" -> ex.getDescription();
      case "SIGNATURE" -> ex.getFunctionSignature();
      case "SOLUTION" -> ex.getSolutionCode();
      default -> "";
    };
  }

  @GET
  public Response getAllExercises() {
    return Response.ok(exerciseRepository.findAll().stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    return exerciseRepository.findById(id).map(ExerciseResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build()).orElse(Response.status(404).build());
  }

  @GET @Path("/teacher/{teacherId}")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    Objects.requireNonNull(teacherId);
    return Response.ok(exerciseRepository.findByTeacherId(teacherId).stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET @Path("/user/{userId}/solved")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    Objects.requireNonNull(userId);
    return Response.ok(answerRepository.findSolvedExerciseIdsByUser(userId)).build();
  }

  @PUT @Path("/{id}") @Transactional
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice introuvable"));

    ex.updateContent(dto.title(), dto.description(), dto.difficulty(), dto.language(), dto.functionSignature(), dto.solutionCode());
    ex.setPublished(dto.published());

    saveConcepts(ex, dto.concepts());

    testCaseRepository.delete(id);
    ex.clearTestCases();
    saveTestCasesFromDto(ex, dto.testCases());
    logger.info("Mise a jour de l'exercice ID: {} (Publie: {})", id, dto.published());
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
    var order = 1;
    for (var tc : tests) {
      testCaseRepository.save(new TestCase(tc.junitCode(), order++, tc.visible(), ex));
    }
  }

  private void saveTestCasesFromDto(Exercise ex, List<UpdateExerciseDTO.TestCaseDTO> tests) {
    var order = 1;
    for (var tcDto : tests) {
      testCaseRepository.save(new TestCase(tcDto.junitCode(), order++, tcDto.visible(), ex));
    }
  }

  @DELETE @Path("/{id}") @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    exerciseRepository.delete(id);
    logger.info("Suppression de l'exercice ID: {}", id);
    return Response.noContent().build();
  }
}