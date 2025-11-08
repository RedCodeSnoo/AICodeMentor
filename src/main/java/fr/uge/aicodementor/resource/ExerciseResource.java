package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateExerciseDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.repository.ExerciseRepository;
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

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ExerciseResource {

  @Inject
  private ExerciseRepository exerciseRepository;

  @Inject
  private UserRepository userRepository;

  @POST
  @Transactional
  @Operation(summary = "Créer un exercice", description = "Ajoute un nouvel exercice dans la base de données")
  public Response createExercise(
    @RequestBody(description = "Données du nouvel exercice", required = true)
    CreateExerciseDTO dto
  ) {
    try {

      var creator = userRepository.findById(dto.createdById())
        .orElseThrow(() -> new NotFoundException("Utilisateur créateur introuvable"));

      Exercise newExercise = new Exercise(
        dto.title(),
        dto.description(),
        dto.difficulty(),
        dto.language(),
        dto.functionSignature(),
        dto.solutionCode(),
        creator
      );

      Exercise saved = exerciseRepository.save(newExercise);
      return Response.status(Response.Status.CREATED).entity(saved).build();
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
