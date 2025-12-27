package fr.uge.aicodementor.resources;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.*;
import fr.uge.aicodementor.entity.*;
import fr.uge.aicodementor.repository.*;
import fr.uge.aicodementor.service.*;
import fr.uge.aicodementor.service.llm.LanguageStrategyFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

@Path("/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Exercises", description = "Gestion des exercices de code")
@SuppressWarnings("unused")
public class ExerciseResource {

  private static final Logger logger = LoggerFactory.getLogger(ExerciseResource.class);
  private final ObjectMapper mapper = new ObjectMapper();

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private UserRepository userRepository;
  @Inject private ExerciseGenerator exerciseGenerator;
  @Inject private LLMStreamer llmStreamer;
  @Inject private ExerciseAssembler exerciseAssembler;
  @Inject private ExerciseRefiner exerciseRefiner;
  @Inject private HintProvider hintProvider;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private ConceptRepository conceptRepository;
  @Inject private TestExecutionService testExecutionService;
  @Inject private AnswerRepository answerRepository;
  @Inject private LanguageStrategyFactory strategyFactory;

  @Inject private ExerciseResource self;

  @POST
  @Operation(summary = "Génère un exercice complet (One-shot)")
  @APIResponse(responseCode = "201", description = "Exercice créé", content = @Content(schema = @Schema(implementation = ExerciseResponseDTO.class)))
  public Response createExercise(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Lancement génération One-Shot: {}", dto.prompt());
    var result = exerciseGenerator.generateExercise(dto.prompt(), dto.language());
    var savedDto = self.doTransactionalSave(dto.teacherId(), result);
    return Response.status(Response.Status.CREATED).entity(savedDto).build();
  }

  @POST
  @Path("/generate/stream")
  @Produces(MediaType.TEXT_PLAIN)
  @Operation(summary = "Génère un exercice en Streaming")
  @APIResponse(responseCode = "200", description = "Flux de tokens texte")
  public Response generateExerciseStream(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Démarrage flux streaming (Prof: {}, Lang: {})", dto.teacherId(), dto.language());

    StreamingOutput stream = output -> {
      try {
        writeToStream(output, ">>> CONNEXION ÉTABLIE\n" + " ".repeat(8192));

        processStreamingGeneration(output, dto);

      } catch (UncheckedIOException e) {
        handleStreamingError(output, e.getCause());
      } catch (RuntimeException e) {
        logger.error("Erreur inattendue pendant le streaming", e);
        writeSafeError(output, e.getMessage());
      }
    };

    return Response.ok(stream).build();
  }

  private void processStreamingGeneration(OutputStream output, CreateExercisePromptDTO dto) {
    var buffers = new GenerationBuffers();

    streamStep(output, "SKELETON", token ->
      llmStreamer.stream(GenerationStep.SKELETON, dto.prompt(), dto.language(), token), buffers.json);

    streamStep(output, "SOLUTION", token ->
      llmStreamer.stream(GenerationStep.SOLUTION, buffers.json.toString(), dto.language(), token), buffers.sol);

    streamStep(output, "TEST", token ->
      llmStreamer.stream(GenerationStep.TESTS, buffers.json.toString(), dto.language(), token), buffers.test);

    var finalResult = exerciseAssembler.assemble(buffers.json.toString(), buffers.sol.toString(), buffers.test.toString());
    var savedDto = self.doTransactionalSave(dto.teacherId(), finalResult);

    writeToStream(output, "\n[STEP]DONE:" + savedDto.id() + "\n");
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public ExerciseResponseDTO doTransactionalSave(Long teacherId, LLMGenerationResultDTO result) {
    var creator = userRepository.findById(teacherId)
      .orElseThrow(() -> new NotFoundException("Prof introuvable"));

    var lang = parseLanguage(result.language());
    var diff = parseDifficulty(result.difficulty());

    logger.info("Transaction active: Sauvegarde exercice '{}'", result.title());

    var newEx = new Exercise(
      result.title(), result.description(), diff, lang,
      result.functionSignature(), result.solutionCode(), creator
    );

    saveConcepts(newEx, result.concepts());
    var saved = exerciseRepository.save(newEx);
    saveTestCases(saved, result.testCases());
    return ExerciseResponseDTO.fromEntity(saved);
  }

  @POST
  @Path("/{id}/verify")
  @Operation(summary = "Vérifie une solution étudiante")
  public Response verifySolution(@PathParam("id") Long id, VerifyRequestDTO dto) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(dto);
    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    var tempTests = createTempTestCases(dto.testCodes(), exercise);
    var result = testExecutionService.executeCode(dto.solutionCode(), tempTests);
    return Response.ok(result).build();
  }

  @POST
  @Path("/{id}/refine")
  @Transactional
  @Operation(summary = "Raffine une partie de l'exercice via LLM")
  public Response refineExercise(@PathParam("id") Long id, RefineRequestDTO dto) {
    Objects.requireNonNull(id);
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    var context = buildRefineContext(ex, dto);
    var contentToRefine = determineContentToRefine(ex, dto);

    var result = exerciseRefiner.modifyExercise(dto.targetType(), dto.instruction(), contentToRefine, context);
    return buildRefineResponse(result, dto.targetType(), ex.getLanguage());
  }

  @POST
  @Path("/{id}/hint")
  @Operation(summary = "Génère un indice contextuel")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Objects.requireNonNull(id);
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    var cached = findCachedHint(id, request.userId(), request.testCaseId());
    if (cached != null) return cached;

    var hint = hintProvider.generateHint(ex.getDescription(), ex.getSolutionCode(), request.studentCode(), request.failingTestCode(), request.errorMessage());
    saveHintIfPossible(id, request.userId(), request.testCaseId(), hint);
    return hint;
  }

  @GET
  @Path("/teacher/{teacherId}")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    var list = exerciseRepository.findByTeacherId(teacherId).stream().map(ExerciseResponseDTO::fromEntity).toList();
    return Response.ok(list).build();
  }

  @GET
  @Path("/user/{userId}/solved")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    return Response.ok(answerRepository.findSolvedExerciseIdsByUser(userId)).build();
  }

  @GET
  public Response getAllExercises() {
    var list = exerciseRepository.findAll().stream().map(ExerciseResponseDTO::fromEntity).toList();
    return Response.ok(list).build();
  }

  @GET
  @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id)
      .map(ExerciseResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }

  @PUT
  @Path("/{id}")
  @Transactional
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    ex.updateContent(dto.title(), dto.description(), dto.difficulty(), dto.language(), dto.functionSignature(), dto.solutionCode());
    ex.setPublished(dto.published());
    saveConcepts(ex, dto.concepts());
    ex.clearTestCases();
    saveTestCasesFromDto(ex, dto.testCases());
    return Response.ok(ExerciseResponseDTO.fromEntity(ex)).build();
  }

  // --- Private Utilities : Streaming ---

  private void streamStep(OutputStream output, String label, Consumer<Consumer<String>> generatorCall, StringBuilder buffer) {
    writeToStream(output, "\n\n>>> GÉNÉRATION " + label + "...\n");
    generatorCall.accept(token -> {
      buffer.append(token);
      writeToStream(output, token);
    });
  }

  private void writeToStream(OutputStream os, String data) {
    try {
      os.write(data.getBytes(StandardCharsets.UTF_8));
      os.flush();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void writeSafeError(OutputStream os, String msg) {
    try {
      os.write(("\n[ERROR] " + msg + "\n").getBytes(StandardCharsets.UTF_8));
      os.flush();
    } catch (IOException ignored) {}
  }

  private void handleStreamingError(OutputStream output, Throwable e) {
    if (isClientDisconnect(e)) {
      logger.warn("🛑 Flux interrompu par l'utilisateur.");
    } else {
      logger.error("🔥 Erreur IO pendant le streaming", e);
      writeSafeError(output, e.getMessage());
    }
  }

  private boolean isClientDisconnect(Throwable e) {
    while (e != null) {
      var msg = e.getMessage();
      if (msg != null && (msg.toLowerCase().contains("broken pipe") || msg.contains("connection reset") || msg.contains("stream closed"))) {
        return true;
      }
      e = e.getCause();
    }
    return false;
  }

  // --- Private Utilities : Persistence ---

  private Concept tryCreateConcept(String name) {
    try {
      return conceptRepository.save(new Concept(name));
    } catch (PersistenceException e) {
      return conceptRepository.findByName(name).orElseThrow();
    }
  }

  private record TestCaseData(String code, boolean visible) {}

  private void saveTestCases(Exercise ex, List<LLMGenerationResultDTO.TestCaseDTO> tests) {
    var data = tests.stream().map(t -> new TestCaseData(t.junitCode(), t.visible())).toList();
    saveTestCasesInternal(ex, data);
  }

  private void saveTestCasesFromDto(Exercise ex, List<UpdateExerciseDTO.TestCaseDTO> tests) {
    var data = tests.stream().map(t -> new TestCaseData(t.junitCode(), t.visible())).toList();
    saveTestCasesInternal(ex, data);
  }

  private void saveTestCasesInternal(Exercise ex, List<TestCaseData> tests) {
    var i = 1;
    for (var t : tests) {
      testCaseRepository.save(new TestCase(t.code(), i++, t.visible(), ex));
    }
  }

  private void saveConcepts(Exercise ex, List<String> concepts) {
    ex.clearConcepts();
    for (var n : concepts) {
      if (n.isBlank()) continue;
      ex.addConcept(conceptRepository.findByName(n).orElseGet(() -> tryCreateConcept(n)));
    }
  }

  // --- Private Utilities : Logic ---

  private Language parseLanguage(String langStr) {
    try {
      return Language.valueOf(langStr.toUpperCase());
    } catch (IllegalArgumentException | NullPointerException e) {
      return Language.JAVA;
    }
  }

  private Difficulty parseDifficulty(String diffStr) {
    try {
      return Difficulty.valueOf(diffStr.toUpperCase().trim());
    } catch (IllegalArgumentException | NullPointerException e) {
      return Difficulty.L1;
    }
  }

  private ExerciseContext buildRefineContext(Exercise ex, RefineRequestDTO dto) {
    var sol = dto.contextSolution() != null ? dto.contextSolution() : ex.getSolutionCode();
    var sig = dto.contextSignature() != null ? dto.contextSignature() : ex.getFunctionSignature();
    var desc = dto.contextDescription() != null ? dto.contextDescription() : ex.getDescription();
    var existingTests = ex.getTestCases().stream().map(TestCase::getJunitCode).toList();
    return new ExerciseContext(desc, sig, sol, existingTests, ex.getLanguage());
  }

  private String determineContentToRefine(Exercise ex, RefineRequestDTO dto) {
    if ("REGENERATE_TESTS".equals(dto.targetType())) return ex.getSolutionCode();
    if (dto.currentContent() != null && !dto.currentContent().isBlank()) return dto.currentContent();
    if ("TEST".equals(dto.targetType()) && dto.targetId() != null) {
      return testCaseRepository.findById(dto.targetId()).map(TestCase::getJunitCode).orElse("");
    }
    return switch (dto.targetType()) {
      case "TITLE" -> ex.getTitle();
      case "DESCRIPTION" -> ex.getDescription();
      case "SIGNATURE" -> ex.getFunctionSignature();
      case "SOLUTION" -> ex.getSolutionCode();
      default -> "";
    };
  }

  private Response buildRefineResponse(String result, String targetType, Language lang) {
    var jsonRes = mapper.createObjectNode();
    if ("REGENERATE_TESTS".equals(targetType)) {
      var tests = strategyFactory.get(lang).parser().parseTests(result);
      var testsArray = mapper.createArrayNode();
      tests.forEach(t -> testsArray.add(t.junitCode()));
      jsonRes.set("tests", testsArray);
      jsonRes.put("type", "TEST_LIST");
    } else {
      jsonRes.put("result", result);
      jsonRes.put("type", "SINGLE_STRING");
    }
    return Response.ok(jsonRes).build();
  }

  private List<TestCase> createTempTestCases(List<String> codes, Exercise ex) {
    var l = new ArrayList<TestCase>();
    var i = 1;
    if (codes != null) for (var c : codes) l.add(new TestCase(c, i++, true, ex));
    return l;
  }

  private String findCachedHint(Long eid, Long uid, Long tcid) {
    return answerRepository.findLatestByExerciseAndUser(eid, uid)
      .flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcid)).findFirst())
      .filter(r -> r.getHint() != null && !r.getHint().equals("Pas d'indice."))
      .map(AnswerResult::getHint).orElse(null);
  }

  private void saveHintIfPossible(Long eid, Long uid, Long tcid, String hint) {
    answerRepository.findLatestByExerciseAndUser(eid, uid)
      .flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcid)).findFirst())
      .ifPresent(r -> answerRepository.saveHint(r.getId(), hint));
  }

  private static class GenerationBuffers {
    final StringBuilder json = new StringBuilder();
    final StringBuilder sol = new StringBuilder();
    final StringBuilder test = new StringBuilder();
  }
}