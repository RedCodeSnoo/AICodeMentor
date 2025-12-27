package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.AnswerResponseDTO;
import fr.uge.aicodementor.dto.CreateAnswerDTO;
import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.AnswerResult;
import fr.uge.aicodementor.repository.AnswerRepository;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.TestExecutionService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

@Path("/answers")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
public class AnswerResource {
  private static final Logger logger = LoggerFactory.getLogger(AnswerResource.class);

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private AnswerRepository answerRepository;
  @Inject private UserRepository userRepository;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private TestExecutionService testService;

  @POST
  @Transactional
  @Operation(summary = "Soumet une réponse")
  public Response create(CreateAnswerDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Nouvelle soumission recue pour l'exercice ID: {} par l'utilisateur ID: {}", dto.exerciseId(), dto.answeredById());
    var exercise = exerciseRepository.findById(dto.exerciseId())
      .orElseThrow(() -> new NotFoundException("Exercice introuvable"));
    var user = userRepository.findById(dto.answeredById())
      .orElseThrow(() -> new NotFoundException("Utilisateur introuvable"));

    var result = testService.executeCode(dto.code(), testCaseRepository.findByExercise(exercise));
    logger.info("Code execute pour user: {} - Status: {}", dto.answeredById(), result.globalStatus());
    var answer = new Answer(dto.code(), result.globalStatus(), result.feedback(), user, exercise);

    attachResults(result, answer);
    answerRepository.save(answer);
    logger.info("Reponse enregistree pour user: {} sur exercice: {} - Status: {}", dto.answeredById(), dto.exerciseId(), result.globalStatus());
    return Response.status(Response.Status.CREATED).entity(result).build();
  }

  private void attachResults(SubmissionResultDTO result, Answer answer) {
    for (var r : result.results()) {
      if (r.testCaseId() != null) {
        testCaseRepository.findById(r.testCaseId()).ifPresent(tc -> {
          var msg = r.message() == null ? "" : r.message();
          var hint = r.hint() == null ? "Pas d'indice." : r.hint();
          answer.internalAddResult(new AnswerResult(r.passed(), msg, hint, 0, tc, answer));
        });
      }
    }
  }

  @GET
  @Path("/last/user/{userId}/exercise/{exerciseId}")
  @Transactional
  public Response getLastAnswer(@PathParam("userId") Long userId, @PathParam("exerciseId") Long exerciseId) {
    Objects.requireNonNull(userId);
    Objects.requireNonNull(exerciseId);
    logger.debug("Recuperation de la derniere reponse pour user: {} et exercice: {}", userId, exerciseId);
    return answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
      .map(AnswerResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }
}