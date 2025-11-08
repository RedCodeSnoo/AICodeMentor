package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateExerciseDTO;
import fr.uge.aicodementor.dto.CreateTestCaseDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.List;

@Path("/api/testcases")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TestCaseResource {

  @Inject
  private ExerciseRepository exerciseRepository;

  @Inject
  private TestCaseRepository testCaseRepository;

  @POST
  @Transactional
  @Operation(summary = "Créer un Test Case", description = "Ajoute un nouveau test case dans la base de données")
  public Response create(
    @RequestBody(description = "Données du nouveau test case", required = true)
    CreateTestCaseDTO dto
  ) {
    try {

      var exercise = exerciseRepository.findById(dto.exerciseId())
        .orElseThrow(() -> new NotFoundException("Exercice lié introuvable"));

      TestCase newTestCase = new TestCase(
        dto.input(),
        dto.expectedOutput(),
        dto.orderIndex(),
        dto.visible(),
        exercise
      );

      TestCase saved = testCaseRepository.save(newTestCase);
      return Response.status(Response.Status.CREATED).entity(saved).build();
    } catch (Exception e) {
      System.err.println("Erreur lors de la création : " + e.getMessage());
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur interne lors de la création du test case.\"}")
        .build();
    }
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  public Response delete(@PathParam("id") Long id) {
    testCaseRepository.delete(id);
    return Response.noContent().build();
  }

  @GET
  @Operation(summary = "Lister les test cases", description = "Retourne tous les test cases disponibles")
  public Response getAll() {
    return Response.ok(testCaseRepository.findAll()).build();
  }

  @GET
  @Path("/exercise/{id}")
  @Operation(summary = "Trouver les test cases d'un exercice", description = "Récupère tous les test cases d'un exercice par son Id.")
  public Response getByExercise(@PathParam("id") Long id) {
    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice non trouvé avec l'ID: " + id));
    return Response.ok(testCaseRepository.findByExercise(exercise)).build();
  }
}
