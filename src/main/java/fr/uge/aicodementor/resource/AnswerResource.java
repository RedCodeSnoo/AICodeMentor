package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.AnswerResponseDTO;
import fr.uge.aicodementor.dto.CreateAnswerDTO;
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
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.Objects;
import java.util.stream.Collectors;

@Path("/api/answers")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AnswerResource {

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private AnswerRepository answerRepository;
  @Inject private UserRepository userRepository;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private TestExecutionService testService;

  @POST
  @Transactional
  @Operation(summary = "Soumet une réponse")
  public Response create(@RequestBody CreateAnswerDTO dto) {
    Objects.requireNonNull(dto);
    try {
      var exercise = exerciseRepository.findById(dto.exerciseId())
        .orElseThrow(() -> new NotFoundException("Exercice introuvable"));
      var user = userRepository.findById(dto.answeredById())
        .orElseThrow(() -> new NotFoundException("Utilisateur introuvable"));

      var freshTests = testCaseRepository.findByExercise(exercise);


      var resultDTO = testService.executeCode(dto.code(), freshTests);

      var newAnswer = new Answer(dto.code(), resultDTO.globalStatus(), resultDTO.feedback(), user, exercise);

      for (var testRes : resultDTO.results()) {
        if (testRes.testCaseId() != null) {
          var linkedTestCaseOpt = testCaseRepository.findById(testRes.testCaseId());
          if (linkedTestCaseOpt.isPresent()) {
            var realTestCase = linkedTestCaseOpt.get();
            var answerResult = new AnswerResult(
              testRes.passed(),
              testRes.message() == null ? "" : testRes.message(),
              testRes.hint() == null ? "Pas d'indice." : testRes.hint(),
              0, realTestCase, newAnswer
            );

            newAnswer.internalAddResult(answerResult);
          }
        }
      }
      answerRepository.save(newAnswer);

      return Response.status(Response.Status.CREATED).entity(resultDTO).build();

    } catch (Exception e) {
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur : " + e.getMessage() + "\"}")
        .build();
    }
  }

  @DELETE @Path("/{id}") @Transactional
  public Response delete(@PathParam("id") Long id) {
    answerRepository.delete(id);
    return Response.noContent().build();
  }

  @GET
  @Transactional
  public Response getAll() {
    var dtos = answerRepository.findAll().stream()
      .map(AnswerResponseDTO::fromEntity)
      .collect(Collectors.toList());
    return Response.ok(dtos).build();
  }

  @GET @Path("/user/{id}")
  @Transactional
  public Response getByUser(@PathParam("id") Long id) {
    var user = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User introuvable"));
    var dtos = answerRepository.findByUser(user).stream()
      .map(AnswerResponseDTO::fromEntity)
      .collect(Collectors.toList());
    return Response.ok(dtos).build();
  }

  @GET @Path("/last/user/{userId}/exercise/{exerciseId}")
  @Transactional
  public Response getLastAnswer(@PathParam("userId") Long userId, @PathParam("exerciseId") Long exerciseId) {
    return answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
      .map(AnswerResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }
}