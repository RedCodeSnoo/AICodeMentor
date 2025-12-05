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
  @Operation(summary = "Soumet une réponse", description = "Compile, teste et sauvegarde le résultat.")
  public Response create(@RequestBody CreateAnswerDTO dto) {
    try {
      var exercise = exerciseRepository.findById(dto.exerciseId())
        .orElseThrow(() -> new NotFoundException("Exercice introuvable"));

      var user = userRepository.findById(dto.answeredById())
        .orElseThrow(() -> new NotFoundException("Utilisateur introuvable"));

      // 1. Exécution
      SubmissionResultDTO resultDTO = testService.executeCode(dto.code(), exercise);

      // 2. Création du Parent (Answer)
      var newAnswer = new Answer(
        dto.code(),
        resultDTO.globalStatus(),
        resultDTO.feedback(),
        user,
        exercise
      );

      // 3. Création des Enfants (AnswerResult) uniquement si on a des tests liés
      for (SubmissionResultDTO.TestResultDTO testRes : resultDTO.results()) {

        // IMPORTANT : Ton entité interdit testCase = null.
        // Si c'est une erreur globale (compilation), testCaseId sera null, donc on ne crée pas de Result detail.
        if (testRes.testCaseId() != null) {

          var linkedTestCase = testCaseRepository.findById(testRes.testCaseId())
            .orElseThrow(() -> new NotFoundException("TestCase lié introuvable (ID: " + testRes.testCaseId() + ")"));

          // Gestion des nulls pour respecter ton Objects.requireNonNull
          String safeHint = (testRes.hint() == null) ? "Pas d'indice disponible." : testRes.hint();
          String safeMessage = (testRes.message() == null) ? "" : testRes.message();

          new AnswerResult(
            testRes.passed(),
            safeMessage,
            safeHint,
            0, // executionTimeMs (On met 0 pour l'instant, on pourra l'améliorer plus tard)
            linkedTestCase,
            newAnswer
            // Note: Pas besoin de newAnswer.internalAddResult(...) ici,
            // ton constructeur le fait déjà !
          );
        }
      }

      answerRepository.save(newAnswer);

      return Response.status(Response.Status.CREATED).entity(resultDTO).build();

    } catch (Exception e) {
      e.printStackTrace();
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur lors de l'exécution : " + e.getMessage() + "\"}")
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