package fr.uge.aicodementor.resources;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.uge.aicodementor.dto.*;
import fr.uge.aicodementor.entity.*;
import fr.uge.aicodementor.repository.*;
import fr.uge.aicodementor.service.execution.TestExecutionService;
import fr.uge.aicodementor.service.generation.*;
import fr.uge.aicodementor.service.llm.strategy.LanguageStrategyFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

@Path("/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Exercises", description = "Gestion des exercices de code")
// Justification: Classe injectée via CDI et utilisée par le framework JAX-RS
@SuppressWarnings("unused")
public class ExerciseResource {

  private static final Logger logger = LoggerFactory.getLogger(ExerciseResource.class);
  private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

  private final ObjectMapper mapper = new ObjectMapper();

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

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

  private static final Object STATIC_SAVE_LOCK = new Object();

  @POST
  @Operation(summary = "Génère un exercice complet")
  @APIResponse(responseCode = "201", description = "Exercice créé", content = @Content(schema = @Schema(implementation = ExerciseResponseDTO.class)))
  public Response createExercise(CreateExercisePromptDTO promptDTO) {
    Objects.requireNonNull(promptDTO);
    logger.info("Lancement génération One-Shot: {}", promptDTO.prompt());
    var result = exerciseGenerator.generateExercise(promptDTO.prompt(), promptDTO.language());
    ExerciseResponseDTO savedDto;
    synchronized (STATIC_SAVE_LOCK) {
      savedDto = self.doTransactionalSave(promptDTO.teacherId(), result);
    }
    return Response.status(Response.Status.CREATED).entity(savedDto).build();
  }

  @POST
  @Path("/generate/stream")
  @Produces(MediaType.TEXT_PLAIN)
  @Operation(summary = "Génère un exercice en Streaming")
  @APIResponse(responseCode = "200", description = "Flux de tokens. Fin marquée par [STEP]DONE ou [STEP]FAILED")
  public Response generateExerciseStream(CreateExercisePromptDTO promptDTO) {
    Objects.requireNonNull(promptDTO);
    logger.info("Démarrage flux streaming (Prof: {}, Lang: {})", promptDTO.teacherId(), promptDTO.language());
    StreamingOutput stream = output -> {
      try {
        writeToStream(output, ">>> CONNEXION ÉTABLIE\n" + " ".repeat(8192));
        processStreamingGeneration(output, promptDTO);
      } catch (UncheckedIOException ioException) {
        handleStreamingError(output, ioException.getCause());
      } catch (ExerciseGenerationException generationError) {
        handleGenerationError(output, "Erreur de génération", generationError);
      } catch (PersistenceException persistenceError) {
        handleGenerationError(output, "Erreur de persistance", persistenceError);
      }
    };
    return Response.ok(stream).build();
  }


  private void processStreamingGeneration(OutputStream output, CreateExercisePromptDTO promptDTO) {
    try {
      executeGenerationPipeline(output, promptDTO);
    } catch (ExerciseGenerationException generationError) {
      logger.error("Erreur lors de la génération", generationError);
      writeSafeError(output, "Erreur génération: " + generationError.getMessage());
      writeFailedSignal(output);
      throw generationError;
    } catch (PersistenceException persistenceError) {
      logger.error("Erreur lors de la persistance", persistenceError);
      writeSafeError(output, "Erreur BD: " + persistenceError.getMessage());
      writeFailedSignal(output);
      throw new RuntimeException("Persistance échouée", persistenceError);
    }
  }

  private void executeGenerationPipeline(OutputStream out, CreateExercisePromptDTO dto) {
    var buffers = new GenerationBuffers();
    streamStep(out, "SKELETON", token -> llmStreamer.stream(GenerationStep.SKELETON, dto.prompt(), dto.language(), token), buffers.json);
    var cleanJson = extractAndValidateJson(buffers.json.toString());
    streamStep(out, "SOLUTION", token -> llmStreamer.stream(GenerationStep.SOLUTION, cleanJson, dto.language(), token), buffers.sol);
    streamStep(out, "TEST", token -> llmStreamer.stream(GenerationStep.TESTS, cleanJson, dto.language(), token), buffers.test);
    writeToStream(out, "%n>>> ASSEMBLAGE ET SAUVEGARDE...%n");
    var res = exerciseAssembler.assemble(cleanJson, buffers.sol.toString(), buffers.test.toString());
    if (res == null) throw new ExerciseGenerationException("L'assemblage a échoué (résultat null).");
    writeToStream(out, "%n>>> SAUVEGARDE EN COURS...%n");
    ExerciseResponseDTO saved;
    synchronized (STATIC_SAVE_LOCK) {
      saved = self.doTransactionalSave(dto.teacherId(), res);
    }
    logger.info("Sauvegarde réussie (ID: {}).", saved.id());
    writeToStream(out, "%n[STEP]DONE:" + saved.id() + "%n");
  }

  @Transactional
  public ExerciseResponseDTO doTransactionalSave(Long teacherId, LLMGenerationResultDTO result) {
    Objects.requireNonNull(teacherId, "TeacherID ne peut pas être null");
    Objects.requireNonNull(result, "Le résultat de génération ne peut pas être null");
    validateExerciseData(result);
    var creator = userRepository.findById(teacherId)
      .orElseThrow(() -> new NotFoundException("Professeur introuvable avec l'ID : " + teacherId));
    var newExercise = createExerciseEntity(result, creator);
    logger.info("Transaction active: Sauvegarde exercice '{}'", result.title());
    saveConcepts(newExercise, result.concepts());
    var savedExercise = exerciseRepository.save(newExercise);
    saveTestCases(savedExercise, result.testCases());
    entityManager.flush();
    return ExerciseResponseDTO.fromEntity(savedExercise);
  }

  private void validateExerciseData(LLMGenerationResultDTO result) {
    if (result.title() == null || result.title().isBlank()) {
      throw new IllegalArgumentException("Le titre généré est invalide.");
    }
  }

  private Exercise createExerciseEntity(LLMGenerationResultDTO result, User creator) {
    var language = parseLanguage(result.language());
    var difficulty = parseDifficulty(result.difficulty());
    return new Exercise(result.title(), result.description(), difficulty, language,
      result.functionSignature(), result.solutionCode(), creator);
  }

  @POST
  @Path("/{id}/verify")
  @Operation(summary = "Vérifie une solution étudiante")
  @APIResponse(responseCode = "200", description = "Résultat de vérification")
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public Response verifySolution(@PathParam("id") Long id, VerifyRequestDTO verifyDTO) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(verifyDTO);
    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    var tempTests = createTempTestCases(verifyDTO.testCodes(), exercise);
    var result = testExecutionService.executeCode(verifyDTO.solutionCode(), tempTests);
    return Response.ok(result).build();
  }

  @POST
  @Path("/{id}/refine")
  @Transactional
  @Operation(summary = "Raffine une partie de l'exercice via LLM")
  @APIResponse(responseCode = "200", description = "Exercice raffiné")
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public Response refineExercise(@PathParam("id") Long id, RefineRequestDTO refineDTO) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(refineDTO);
    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));

    var context = buildRefineContext(exercise, refineDTO);
    var contentToRefine = determineContentToRefine(exercise, refineDTO);
    var result = exerciseRefiner.modifyExercise(refineDTO.targetType(), refineDTO.instruction(), contentToRefine, context);

    return buildRefineResponse(result, refineDTO.targetType(), exercise.getLanguage());
  }

  @POST
  @Path("/{id}/hint")
  @Operation(summary = "Génère un indice contextuel")
  @APIResponse(responseCode = "200", description = "Indice généré")
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public String getHint(@PathParam("id") Long id, HintRequestDTO hintRequest) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(hintRequest);
    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));

    var cachedHint = findCachedHint(id, hintRequest.userId(), hintRequest.testCaseId());
    if (cachedHint != null) return cachedHint;

    var hint = hintProvider.generateHint(exercise.getDescription(), exercise.getSolutionCode(),
      hintRequest.studentCode(), hintRequest.failingTestCode(), hintRequest.errorMessage());

    saveHintIfPossible(id, hintRequest.userId(), hintRequest.testCaseId(), hint);
    return hint;
  }

  @GET
  @Path("/teacher/{teacherId}")
  @Operation(summary = "Récupère les exercices d'un professeur")
  @APIResponse(responseCode = "200", description = "Liste des exercices")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    Objects.requireNonNull(teacherId);
    var list = exerciseRepository.findByTeacherId(teacherId).stream()
      .map(ExerciseResponseDTO::fromEntity).toList();
    return Response.ok(list).build();
  }

  @GET
  @Path("/user/{userId}/solved")
  @Operation(summary = "Récupère les IDs des exercices résolus")
  @APIResponse(responseCode = "200", description = "Liste des IDs d'exercices résolus")
  public Response getSolvedExerciseIds(@PathParam("userId") Long userId) {
    Objects.requireNonNull(userId);
    return Response.ok(answerRepository.findSolvedExerciseIdsByUser(userId)).build();
  }

  @GET
  @Operation(summary = "Récupère tous les exercices")
  @APIResponse(responseCode = "200", description = "Liste de tous les exercices")
  public Response getAllExercises() {
    var list = exerciseRepository.findAll().stream()
      .map(ExerciseResponseDTO::fromEntity).toList();
    return Response.ok(list).build();
  }

  @GET
  @Path("/{id}")
  @Operation(summary = "Récupère un exercice par ID")
  @APIResponse(responseCode = "200", description = "Exercice trouvé", content = @Content(schema = @Schema(implementation = ExerciseResponseDTO.class)))
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public Response getById(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    return exerciseRepository.findById(id)
      .map(ExerciseResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  @Operation(summary = "Supprime un exercice")
  @APIResponse(responseCode = "204", description = "Exercice supprimé")
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public Response deleteExercise(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }

  @PUT
  @Path("/{id}")
  @Transactional
  @Operation(summary = "Met à jour un exercice existant")
  @APIResponse(responseCode = "200", description = "Exercice mis à jour", content = @Content(schema = @Schema(implementation = ExerciseResponseDTO.class)))
  @APIResponse(responseCode = "404", description = "Exercice non trouvé")
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO updateDTO) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(updateDTO);

    var exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exo introuvable"));
    exercise.updateContent(updateDTO.title(), updateDTO.description(), updateDTO.difficulty(),
      updateDTO.language(), updateDTO.functionSignature(), updateDTO.solutionCode());
    exercise.setPublished(updateDTO.published());

    saveConcepts(exercise, updateDTO.concepts());
    exercise.clearTestCases();
    saveTestCasesFromDto(exercise, updateDTO.testCases());
    return Response.ok(ExerciseResponseDTO.fromEntity(exercise)).build();
  }

  // --- Private Utilities: Streaming ---

  private void streamStep(OutputStream output, String label, Consumer<Consumer<String>> generatorCall, StringBuilder buffer) {
    var timestamp = LocalTime.now().format(TIME_FORMATTER);
    writeToStream(output, String.format("%n%n[%s] >>> GÉNÉRATION %s...%n", timestamp, label));
    generatorCall.accept(token -> {
      buffer.append(token);
      writeToStream(output, token);
    });
  }

  private void writeToStream(OutputStream os, String data) {
    try {
      os.write(data.getBytes(StandardCharsets.UTF_8));
      os.flush();
    } catch (IOException ioException) {
      throw new UncheckedIOException(ioException);
    }
  }

  private String extractAndValidateJson(String input) {
    if (input == null || input.isBlank()) {
      throw new ExerciseGenerationException("Le LLM a retourné un contenu vide.");
    }

    var extracted = extractJsonContent(input);
    if (extracted.isBlank() || extracted.equals("{}")) {
      throw new ExerciseGenerationException("Le JSON extrait est invalide ou vide.");
    }
    return extracted;
  }

  private String extractJsonContent(String input) {
    var jsonStart = input.indexOf("{");
    var jsonEnd = input.lastIndexOf("}");

    if (isValidJsonBounds(jsonStart, jsonEnd)) {
      return input.substring(jsonStart, jsonEnd + 1);
    }
    return removeJsonMarkdown(input);
  }

  private boolean isValidJsonBounds(int start, int end) {
    return start >= 0 && end > start;
  }

  private String removeJsonMarkdown(String input) {
    return input.replaceAll("```json", "").replaceAll("```", "").trim();
  }

  private void writeSafeError(OutputStream os, String msg) {
    try {
      os.write(("\n[ERROR] " + msg + "\n").getBytes(StandardCharsets.UTF_8));
      os.flush();
    } catch (IOException ioException) {
      logger.trace("Impossible d'écrire l'erreur dans le flux", ioException);
    }
  }

  private void writeFailedSignal(OutputStream output) {
    try {
      writeToStream(output, "%n[STEP]FAILED%n");
    } catch (UncheckedIOException ioException) {
      logger.warn("Client déconnecté, impossible d'écrire FAILED");
    }
  }

  private void handleStreamingError(OutputStream output, Throwable e) {
    if (isClientDisconnect(e)) {
      logger.warn("🛑 Flux interrompu par l'utilisateur.");
    } else {
      logger.error("🔥 Erreur IO pendant le streaming", e);
      writeSafeError(output, e.getMessage());
    }
  }

  private void handleGenerationError(OutputStream output, String errorType, Exception error) {
    logger.error("❌ {} : {}", errorType, error.getMessage());
    writeSafeError(output, errorType + ": " + error.getMessage());
    writeFailedSignal(output);
  }

  private boolean isClientDisconnect(Throwable e) {
    while (e != null) {
      var msg = e.getMessage();
      if (msg != null && (msg.toLowerCase().contains("broken pipe")
        || msg.toLowerCase().contains("connection reset")
        || msg.toLowerCase().contains("stream closed"))) {
        return true;
      }
      e = e.getCause();
    }
    return false;
  }

  // --- Private Utilities: Logic & Persistence ---

  private Concept tryCreateConcept(String name) {
    try {
      return conceptRepository.save(new Concept(name));
    } catch (PersistenceException persistenceError) {
      return conceptRepository.findByName(name).orElseThrow(() ->
        new PersistenceException("Impossible de créer ou retrouver le concept: " + name, persistenceError));
    }
  }

  private record TestCaseData(String code, boolean visible) {}

  private void saveTestCases(Exercise exercise, List<LLMGenerationResultDTO.TestCaseDTO> tests) {
    if (tests == null) return;
    var data = tests.stream().map(t -> new TestCaseData(t.junitCode(), t.visible())).toList();
    saveTestCasesInternal(exercise, data);
  }

  private void saveTestCasesFromDto(Exercise exercise, List<UpdateExerciseDTO.TestCaseDTO> tests) {
    if (tests == null) return;
    var data = tests.stream().map(t -> new TestCaseData(t.junitCode(), t.visible())).toList();
    saveTestCasesInternal(exercise, data);
  }

  private void saveTestCasesInternal(Exercise exercise, List<TestCaseData> tests) {
    var index = 1;
    for (var testCaseData : tests) {
      testCaseRepository.save(new TestCase(testCaseData.code(), index++, testCaseData.visible(), exercise));
    }
  }

  private void saveConcepts(Exercise exercise, List<String> concepts) {
    exercise.clearConcepts();
    if (concepts == null) return;

    for (var conceptName : concepts) {
      if (conceptName == null || conceptName.isBlank()) continue;
      exercise.addConcept(conceptRepository.findByName(conceptName).orElseGet(() -> tryCreateConcept(conceptName)));
    }
  }

  private Language parseLanguage(String langStr) {
    if (langStr == null) return Language.JAVA;
    try {
      return Language.valueOf(langStr.toUpperCase());
    } catch (IllegalArgumentException illegalArgException) {
      logger.debug("Langue inconnue '{}', utilisation du défaut JAVA", langStr);
      return Language.JAVA;
    }
  }

  private Difficulty parseDifficulty(String diffStr) {
    if (diffStr == null) return Difficulty.L1;
    try {
      return Difficulty.valueOf(diffStr.toUpperCase().trim());
    } catch (IllegalArgumentException illegalArgException) {
      logger.debug("Difficulté inconnue '{}', utilisation du défaut L1", diffStr);
      return Difficulty.L1;
    }
  }

  private ExerciseContext buildRefineContext(Exercise exercise, RefineRequestDTO dto) {
    var solution = (dto.contextSolution() != null) ? dto.contextSolution() : exercise.getSolutionCode();
    var signature = (dto.contextSignature() != null) ? dto.contextSignature() : exercise.getFunctionSignature();
    var description = (dto.contextDescription() != null) ? dto.contextDescription() : exercise.getDescription();

    var existingTests = exercise.getTestCases().stream()
      .map(TestCase::getJunitCode)
      .toList();

    return new ExerciseContext(description, signature, solution, existingTests, exercise.getLanguage());
  }

  private String determineContentToRefine(Exercise exercise, RefineRequestDTO dto) {
    if ("REGENERATE_TESTS".equals(dto.targetType())) return exercise.getSolutionCode();
    if (dto.currentContent() != null && !dto.currentContent().isBlank()) return dto.currentContent();
    if ("TEST".equals(dto.targetType()) && dto.targetId() != null) {
      return testCaseRepository.findById(dto.targetId()).map(TestCase::getJunitCode).orElse("");
    }
    return switch (dto.targetType()) {
      case "TITLE" -> exercise.getTitle();
      case "DESCRIPTION" -> exercise.getDescription();
      case "SIGNATURE" -> exercise.getFunctionSignature();
      case "SOLUTION" -> exercise.getSolutionCode();
      default -> "";
    };
  }

  private Response buildRefineResponse(String result, String targetType, Language lang) {
    var jsonRes = mapper.createObjectNode();
    if ("REGENERATE_TESTS".equals(targetType)) {
      var tests = strategyFactory.get(lang).parser().parseTests(result);
      var testsArray = mapper.createArrayNode();
      tests.forEach(test -> testsArray.add(test.junitCode()));
      jsonRes.set("tests", testsArray);
      jsonRes.put("type", "TEST_LIST");
    } else {
      jsonRes.put("result", result);
      jsonRes.put("type", "SINGLE_STRING");
    }
    return Response.ok(jsonRes).build();
  }

  private List<TestCase> createTempTestCases(List<String> codes, Exercise exercise) {
    var list = new ArrayList<TestCase>();
    var index = 1;
    if (codes != null) {
      for (var code : codes) {
        list.add(new TestCase(code, index++, true, exercise));
      }
    }
    return list;
  }

  private String findCachedHint(Long exerciseId, Long userId, Long testCaseId) {
    return answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
      .flatMap(answer -> answer.getResults().stream().filter(r -> r.getTestCase().getId().equals(testCaseId)).findFirst())
      .filter(r -> r.getHint() != null && !r.getHint().equals("Pas d'indice."))
      .map(AnswerResult::getHint).orElse(null);
  }

  private void saveHintIfPossible(Long exerciseId, Long userId, Long testCaseId, String hint) {
    answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
      .flatMap(answer -> answer.getResults().stream().filter(r -> r.getTestCase().getId().equals(testCaseId)).findFirst())
      .ifPresent(r -> answerRepository.saveHint(r.getId(), hint));
  }

  private static class GenerationBuffers {
    final StringBuilder json = new StringBuilder();
    final StringBuilder sol = new StringBuilder();
    final StringBuilder test = new StringBuilder();
  }

  private static class ExerciseGenerationException extends RuntimeException {
    public ExerciseGenerationException(String message) {
      super(message);
    }
  }
}