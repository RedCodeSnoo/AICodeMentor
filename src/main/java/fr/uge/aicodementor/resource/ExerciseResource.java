package fr.uge.aicodementor.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.*;
import fr.uge.aicodementor.entity.*;
import fr.uge.aicodementor.repository.*;
import fr.uge.aicodementor.service.*;
import fr.uge.aicodementor.service.llm.LanguageStrategyFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

@Path("/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused")
public class ExerciseResource {

  private static final Logger logger = LoggerFactory.getLogger(ExerciseResource.class);
  private final ObjectMapper mapper = new ObjectMapper();
  private static final Object SAVE_LOCK = new Object();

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
  @Operation(summary = "Génère un exercice via LLM (One-shot)")
  public Response createExercise(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Lancement génération One-Shot: {}", dto.prompt());
    var result = exerciseGenerator.generateExercise(dto.prompt(), dto.language());
    var savedDto = self.saveExerciseWithTransaction(dto.teacherId(), result);
    return Response.status(Response.Status.CREATED).entity(savedDto).build();
  }

  @POST
  @Path("/generate/stream")
  @Produces(MediaType.TEXT_PLAIN)
  @Consumes(MediaType.APPLICATION_JSON)
  public Response generateExerciseStream(CreateExercisePromptDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Démarrage flux streaming (Prof: {}, Lang: {})", dto.teacherId(), dto.language());

    StreamingOutput stream = output -> {
      try (var writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
        writeToStream(output, ">>> CONNEXION ÉTABLIE\n" + " ".repeat(8192));

        var jsonBuf = new StringBuilder();
        var solBuf = new StringBuilder();
        var testBuf = new StringBuilder();

        executeStep(output, "SKELETON", token ->
          llmStreamer.stream(GenerationStep.SKELETON, dto.prompt(), dto.language(), token), jsonBuf);

        executeStep(output, "SOLUTION", token ->
          llmStreamer.stream(GenerationStep.SOLUTION, jsonBuf.toString(), dto.language(), token), solBuf);

        executeStep(output, "TEST", token ->
          llmStreamer.stream(GenerationStep.TESTS, jsonBuf.toString(), dto.language(), token), testBuf);

        var finalResult = exerciseAssembler.assemble(jsonBuf.toString(), solBuf.toString(), testBuf.toString());
        var savedDto = self.saveExerciseWithTransaction(dto.teacherId(), finalResult);

        writeToStream(output, "\n[STEP]DONE:" + savedDto.id() + "\n");

      } catch (Exception e) {
        handleStreamingError(output, e);
      }
    };
    return Response.ok(stream).build();
  }

  private boolean isClientDisconnect(Throwable e) {
    var cause = e;
    while (cause != null) {
      var msg = cause.getMessage();
      if (msg != null) {
        msg = msg.toLowerCase();
        if (msg.contains("broken pipe") || msg.contains("connection reset") || msg.contains("stream closed") || msg.contains("abort")) {
          return true;
        }
      }
      cause = cause.getCause();
    }
    return false;
  }

  private void handleStreamingError(OutputStream output, Exception e) {
    if (isClientDisconnect(e)) {
      logger.warn("🛑 Flux interrompu par l'utilisateur. Arrêt du traitement.");
    } else {
      logger.error("🔥 Erreur critique pendant le streaming", e);
      try {
        writeToStream(output, "\n[ERROR] " + e.getMessage() + "\n");
      } catch (Exception ignored) {}
    }
  }

  public ExerciseResponseDTO saveExerciseWithTransaction(Long teacherId, LLMGenerationResultDTO result) {
    Objects.requireNonNull(teacherId);
    Objects.requireNonNull(result);
    synchronized (SAVE_LOCK) {
      logger.info("[Thread {}] LOCK", Thread.currentThread().getName());
      try {
        return self.doTransactionalSave(teacherId, result);
      } finally {
        logger.info("[Thread {}] UNLOCK", Thread.currentThread().getName());
      }
    }
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public ExerciseResponseDTO doTransactionalSave(Long teacherId, LLMGenerationResultDTO result) {
    Objects.requireNonNull(teacherId);
    Objects.requireNonNull(result);

    var creator = userRepository.findById(teacherId)
      .orElseThrow(() -> new NotFoundException("Prof introuvable"));

    Language lang;
    try {
      lang = Language.valueOf(result.language().toUpperCase());
    } catch (Exception e) {
      logger.error("Langage invalide reçue du LLM: {}", result.language());
      lang = Language.JAVA;
    }

    Difficulty diff;
    try {
      diff = Difficulty.valueOf(result.difficulty().toUpperCase().trim());
    } catch (Exception e) {
      logger.error("Difficulté invalide reçue du LLM: {}", result.difficulty());
      diff = Difficulty.L1;
    }

    logger.info("""
    ========== SAUVEGARDE EXERCICE ==========
    Titre : {}
    Difficulté : {}
    Langage : {}
    =========================================""",
      result.title(), result.difficulty(), result.language());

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
  @Operation(summary = "Vérifie le code solution")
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
  public Response refineExercise(@PathParam("id") Long id, RefineRequestDTO dto) {
    Objects.requireNonNull(id);
    var ex = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));

    var solution = dto.contextSolution() != null ? dto.contextSolution() : ex.getSolutionCode();
    var signature = dto.contextSignature() != null ? dto.contextSignature() : ex.getFunctionSignature();
    var description = dto.contextDescription() != null ? dto.contextDescription() : ex.getDescription();

    var existingTests = ex.getTestCases().stream().map(TestCase::getJunitCode).toList();

    var context = new ExerciseContext(description, signature, solution, existingTests, ex.getLanguage());

    var contentToRefine = dto.currentContent();

    if ("REGENERATE_TESTS".equals(dto.targetType())) {
      contentToRefine = solution;
    } else if (contentToRefine == null || contentToRefine.isBlank()) {
      if ("TEST".equals(dto.targetType()) && dto.targetId() != null) {
        contentToRefine = testCaseRepository.findById(dto.targetId()).map(TestCase::getJunitCode).orElse("");
      } else {
        contentToRefine = resolveCurrentContent(ex, dto.targetType());
      }
    }

    var result = exerciseRefiner.modifyExercise(dto.targetType(), dto.instruction(), contentToRefine, context);

    var jsonRes = mapper.createObjectNode();

    if ("REGENERATE_TESTS".equals(dto.targetType())) {
      var strategy = strategyFactory.get(ex.getLanguage());
      var tests = strategy.parser().parseTests(result);
      var testsArray = mapper.createArrayNode();
      for(var t : tests) {
        testsArray.add(t.junitCode());
      }
      jsonRes.set("tests", testsArray);
      jsonRes.put("type", "TEST_LIST");
    } else {
      jsonRes.put("result", result);
      jsonRes.put("type", "SINGLE_STRING");
    }

    return Response.ok(jsonRes).build();
  }

  @POST
  @Path("/{id}/hint")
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
    return Response.ok(exerciseRepository.findByTeacherId(teacherId).stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET
  @Path("/user/{userId}/solved")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    return Response.ok(answerRepository.findSolvedExerciseIdsByUser(userId)).build();
  }

  @GET
  public Response getAllExercises() {
    return Response.ok(exerciseRepository.findAll().stream().map(ExerciseResponseDTO::fromEntity).toList()).build();
  }

  @GET
  @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id).map(ExerciseResponseDTO::fromEntity).map(dto -> Response.ok(dto).build()).orElse(Response.status(404).build());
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
    testCaseRepository.delete(id);
    ex.clearTestCases();
    saveTestCasesFromDto(ex, dto.testCases());
    return Response.ok(ExerciseResponseDTO.fromEntity(ex)).build();
  }

  private void executeStep(OutputStream os, String label, Consumer<Consumer<String>> call, StringBuilder buf) {
    writeToStream(os, "\n\n>>> GÉNÉRATION " + label + "...\n");
    call.accept(token -> {
      writeToStream(os, token);
      buf.append(token);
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

  private String resolveCurrentContent(Exercise ex, String type) {
    return switch (type) {
      case "TITLE" -> ex.getTitle();
      case "DESCRIPTION" -> ex.getDescription();
      case "SIGNATURE" -> ex.getFunctionSignature();
      case "SOLUTION" -> ex.getSolutionCode();
      default -> "";
    };
  }

  private List<TestCase> createTempTestCases(List<String> codes, Exercise ex) {
    var l = new ArrayList<TestCase>();
    int i = 1;
    if (codes != null) for (String c : codes) l.add(new TestCase(c, i++, true, ex));
    return l;
  }

  private void saveConcepts(Exercise ex, List<String> concepts) {
    ex.clearConcepts();
    for (var n : concepts) {
      if (n.isBlank()) continue;
      var concept = conceptRepository.findByName(n)
        .orElseGet(() -> {
          try {
            return conceptRepository.save(new Concept(n));
          } catch (Exception e) {
            return conceptRepository.findByName(n).orElseThrow();
          }
        });
      ex.addConcept(concept);
    }
  }

  private void saveTestCases(Exercise ex, List<LLMGenerationResultDTO.TestCaseDTO> tests) {
    var i = 1;
    for (var t : tests) testCaseRepository.save(new TestCase(t.junitCode(), i++, t.visible(), ex));
  }

  private void saveTestCasesFromDto(Exercise ex, List<UpdateExerciseDTO.TestCaseDTO> tests) {
    int i = 1;
    for (var t : tests) testCaseRepository.save(new TestCase(t.junitCode(), i++, t.visible(), ex));
  }

  private String findCachedHint(Long eid, Long uid, Long tcid) {
    return answerRepository.findLatestByExerciseAndUser(eid, uid).flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcid)).findFirst()).filter(r -> r.getHint() != null && !r.getHint().equals("Pas d'indice.")).map(AnswerResult::getHint).orElse(null);
  }

  private void saveHintIfPossible(Long eid, Long uid, Long tcid, String hint) {
    answerRepository.findLatestByExerciseAndUser(eid, uid).flatMap(a -> a.getResults().stream().filter(r -> r.getTestCase().getId().equals(tcid)).findFirst()).ifPresent(r -> answerRepository.saveHint(r.getId(), hint));
  }
}