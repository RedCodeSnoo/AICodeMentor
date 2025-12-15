package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.TestCaseResponseDTO;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;

import java.util.Objects;

@Path("/api/testcases")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
public class TestCaseResource {

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private TestCaseRepository testCaseRepository;

  @GET
  @Path("/exercise/{id}")
  @Operation(summary = "Trouver les test cases d'un exercice")
  public Response getByExercise(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    var exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercice non trouvé avec l'ID: " + id));

    var dtos = testCaseRepository.findByExercise(exercise).stream()
      .map(TestCaseResponseDTO::fromEntity)
      .toList();

    return Response.ok(dtos).build();
  }
}