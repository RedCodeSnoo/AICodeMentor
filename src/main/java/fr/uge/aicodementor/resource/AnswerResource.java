package fr.uge.aicodementor.resource;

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
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

@Path("/api/answers")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AnswerResource {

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

  @POST
  @Transactional
  @Operation(summary = "Soumet une réponse pour exécution", description = "Exécute le code, sauvegarde la réponse et les résultats des tests.")
  public Response create(
    @RequestBody(description = "Données de la nouvelle answer", required = true)
    CreateAnswerDTO dto
  ) {
    try {
      var exercise = exerciseRepository.findById(dto.exerciseId())
        .orElseThrow(() -> new NotFoundException("Exercice lié introuvable"));

      var user = userRepository.findById(dto.answeredById())
        .orElseThrow(() -> new NotFoundException("User lié introuvable"));

      SubmissionResultDTO submissionResult = testService.executeCode(dto.code(), exercise);
      var newAnswer = new Answer(
        dto.code(),
        submissionResult.globalStatus(),
        submissionResult.feedback(),
        user,
        exercise
      );
      for (SubmissionResultDTO.TestResultDTO resultDTO : submissionResult.results()) {
        var testCase = testCaseRepository.findById(resultDTO.testCaseId())
          .orElseThrow(() -> new NotFoundException("TestCase non trouvé"));
        new AnswerResult(
          resultDTO.passed(),
          resultDTO.message(),
          resultDTO.hint(),
          0,
          testCase,
          newAnswer
        );
      }
      answerRepository.save(newAnswer);
      return Response.status(Response.Status.CREATED).entity(submissionResult).build();
    } catch (Exception e) {
      System.err.println("Erreur lors de la création : " + e.getMessage());
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur interne lors de la création de answer.\"}")
        .build();
    }
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  public Response delete(@PathParam("id") Long id) {
    answerRepository.delete(id);
    return Response.noContent().build();
  }

  @GET
  @Operation(summary = "Lister les answers", description = "Retourne toutes les answers disponibles")
  public Response getAll() {
    return Response.ok(answerRepository.findAll()).build();
  }

  @GET
  @Path("/user/{id}")
  @Operation(summary = "Trouver les answer d'un user", description = "Récupère toutes les answers d'un user par son Id.")
  public Response getByUser(@PathParam("id") Long id) {
    var user = userRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("User non trouvé avec l'ID: " + id));
    return Response.ok(answerRepository.findByUser(user)).build();
  }

  @GET
  @Path("/last/user/{userId}/exercise/{exerciseId}")
  @Operation(summary = "Dernière réponse", description = "Récupère la dernière tentative d'un utilisateur pour un exercice donné.")
  public Response getLastAnswer(@PathParam("userId") Long userId, @PathParam("exerciseId") Long exerciseId) {
    return answerRepository.findLatestByExerciseAndUser(exerciseId, userId)
      .map(a -> Response.ok(a).build())
      .orElse(Response.status(Response.Status.NOT_FOUND).build());
  }
}