package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateExercisePromptDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.LLMService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ExerciseResource {

  @Inject
  private ExerciseRepository exerciseRepository;

  @Inject
  private UserRepository userRepository;

  @Inject
  private LLMService llmService;

  @Inject
  private TestCaseRepository testCaseRepository;

  private static final String PROXY_URL = "http://localhost:8080/llm/completions";
  private final HttpClient http = HttpClient.newBuilder()
    .connectTimeout(Duration.ofSeconds(10))
    .build();



  @POST
  @Operation(summary = "Génère un exercice via LLM", description = "Crée un exercice complet à partir d'un prompt.")
  public Response createExercise(
    @RequestBody(description = "Prompt de l'enseignant et son ID", required = true)
    CreateExercisePromptDTO dto
  ) {
    try {
      var creator = userRepository.findById(dto.teacherId())
        .orElseThrow(() -> new NotFoundException("Utilisateur créateur introuvable"));

      String requestBody = """
          {
            "prompt": "%s",
            "n_predict": 200,
            "temperature": 0.7,
            "top_k": 40,
            "top_p": 0.95
          }
          """.formatted(dto.prompt().replace("\"", "\\\""));

      HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create(PROXY_URL))
        .timeout(Duration.ofMinutes(2))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(requestBody))
        .build();

      HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

      if (resp.statusCode() >= 300) {
        return Response.status(resp.statusCode())
          .entity("{\"error\":\"LLM proxy error\"}")
          .build();
      }

      LLMGenerationResultDTO result = new com.fasterxml.jackson.databind.ObjectMapper()
        .readValue(resp.body(), LLMGenerationResultDTO.class);

      // 5. Crée l’exercice et les tests
      Exercise ex = new Exercise(
        result.title(),
        result.description(),
        Difficulty.valueOf(result.difficulty()),
        Language.valueOf(result.language()),
        result.functionSignature(),
        result.solutionCode(),
        creator);
      exerciseRepository.save(ex);

      int order = 1;
      for (var tc : result.testCases()) {
        testCaseRepository.save(
          new TestCase(tc.input(), tc.expectedOutput(), order++, tc.visible(), ex));
      }

      return Response.status(Response.Status.CREATED).entity(ex).build();



      /*LLMGenerationResultDTO result = llmService.generateExercise(dto.prompt());

      Exercise newExercise = new Exercise(
        result.title(),
        result.description(),
        Difficulty.valueOf(result.difficulty()),
        Language.valueOf(result.language()),
        result.functionSignature(),
        result.solutionCode(),
        creator
      );

      Exercise savedExercise = exerciseRepository.save(newExercise);



      int order = 1;
      for (var testCaseDTO : result.testCases()) {
        var newTest = new TestCase(
          testCaseDTO.input(),
          testCaseDTO.expectedOutput(),
          order++,
          testCaseDTO.visible(),
          savedExercise
        );
        testCaseRepository.save(newTest);
      }


      return Response.status(Response.Status.CREATED).entity(savedExercise).build();*/
    } catch (Exception e) {
      System.err.println("Erreur lors de la création : " + e.getMessage());
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur interne lors de la création de l'exercice.\"}")
        .build();
    }
  }

  @GET
  @Operation(summary = "Lister les exercices", description = "Retourne tous les exercices disponibles")
  public Response getAllExercises() {
    List<Exercise> exercises = exerciseRepository.findAll();
    return Response.ok(exercises).build();
  }

  @GET
  @Path("/{id}")
  @Operation(summary = "Trouver un exercice", description = "Retourne un exercice selon son ID")
  public Response getExerciseById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id)
      .map(exercise -> Response.ok(exercise).build())
      .orElse(Response.status(Response.Status.NOT_FOUND)
        .entity("{\"message\":\"Exercice non trouvé.\"}")
        .build());
  }
}