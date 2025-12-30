package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.AnswerResponseDTO;
import fr.uge.aicodementor.dto.CreateAnswerDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO.TestResultDTO;
import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.AnswerResult;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.repository.AnswerRepository;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.MapperService;
import fr.uge.aicodementor.service.execution.TestExecutionService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

@Path("/answers")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Answers", description = "Gestion des soumissions et réponses")
// Justification: Classe injectée via CDI et utilisée par le framework JAX-RS
@SuppressWarnings("unused")
public class AnswerResource {

  private static final Logger logger = LoggerFactory.getLogger(AnswerResource.class);

  @Inject
  private ExerciseRepository exerciseRepository;
  @Inject
  private AnswerRepository answerRepository;
  @Inject
  private UserRepository userRepository;
  @Inject
  private TestCaseRepository testCaseRepository;
  @Inject
  private TestExecutionService testService;

  @Inject
  private MapperService mapper;

  @POST
  @Transactional
  @Operation(summary = "Soumet une réponse à un exercice")
  @APIResponse(responseCode = "201", description = "Soumission traitée", content = @Content(schema = @Schema(implementation = SubmissionResultDTO.class)))
  public Response create(CreateAnswerDTO createAnswerDTO) {
    Objects.requireNonNull(createAnswerDTO);
    logger.info("Nouvelle soumission - Exercice: {}, User: {}", createAnswerDTO.exerciseId(), createAnswerDTO.answeredById());

    var exercise = findExerciseOrThrow(createAnswerDTO.exerciseId());
    var user = findUserOrThrow(createAnswerDTO.answeredById());
    var submissionResult = testService.executeCode(createAnswerDTO.code(), testCaseRepository.findByExercise(exercise));
    saveAnswerWithResults(createAnswerDTO, user, exercise, submissionResult);

    logger.info("Soumission terminée - Statut: {}", submissionResult.globalStatus());
    return Response.status(Response.Status.CREATED).entity(submissionResult).build();
  }

  @GET
  @Path("/last/user/{userId}/exercise/{exerciseId}")
  @Operation(summary = "Récupère la dernière réponse d'un utilisateur pour un exercice")
  @APIResponse(responseCode = "200", description = "Dernière réponse trouvée", content = @Content(schema = @Schema(implementation = AnswerResponseDTO.class)))
  @APIResponse(responseCode = "404", description = "Aucune réponse trouvée")
  @Transactional
  public Response getLastAnswer(@PathParam("userId") Long userId, @PathParam("exerciseId") Long exerciseId) {
    Objects.requireNonNull(userId);
    Objects.requireNonNull(exerciseId);

    logger.debug("Recherche dernière réponse - User: {}, Exo: {}", userId, exerciseId);

    return answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
            .map(mapper::toDto)
            .map(dto -> Response.ok(dto).build())
            .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }

  // --- Private Helpers ---

  private Exercise findExerciseOrThrow(Long id) {
    return exerciseRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Exercice introuvable : " + id));
  }

  private User findUserOrThrow(Long id) {
    return userRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("Utilisateur introuvable : " + id));
  }

  private void saveAnswerWithResults(CreateAnswerDTO dto, User user, Exercise exercise, SubmissionResultDTO result) {
    var answer = new Answer(dto.code(), result.globalStatus(), result.feedback(), user, exercise);
    attachResultsToAnswer(result, answer);
    answerRepository.save(answer);
  }

  private void attachResultsToAnswer(SubmissionResultDTO result, Answer answer) {
    result.results().stream()
            .filter(testResult -> testResult.testCaseId() != null)
            .forEach(testResult -> createAndLinkAnswerResult(testResult, answer));
  }

  private void createAndLinkAnswerResult(TestResultDTO testResult, Answer answer) {
    testCaseRepository.findById(testResult.testCaseId()).ifPresent(testCase -> {
      var message = Objects.requireNonNullElse(testResult.message(), "");
      var hint = Objects.requireNonNullElse(testResult.hint(), "Pas d'indice.");
      var answerResult = new AnswerResult(testResult.passed(), message, hint, 0, testCase, answer);
      answer.internalAddResult(answerResult);
      testCase.internalAddAnswerResult(answerResult);
    });
  }
}