package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.TestCaseResponseDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.service.MapperService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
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

@Path("/testcases")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Test Cases", description = "Gestion des cas de test")
// Justification: Classe injectée via CDI et utilisée par le framework JAX-RS
@SuppressWarnings("unused")
public class TestCaseResource {
  private static final Logger logger = LoggerFactory.getLogger(TestCaseResource.class);

  @Inject
  private ExerciseRepository exerciseRepository;
  @Inject
  private TestCaseRepository testCaseRepository;
  @Inject
  private MapperService mapper;

  @GET
  @Path("/exercise/{id}")
  @Operation(summary = "Récupère les cas de test d'un exercice")
  @APIResponse(responseCode = "200", description = "Liste des cas de test trouvée", content = @Content(schema = @Schema(implementation = TestCaseResponseDTO.class)))
  @APIResponse(responseCode = "404", description = "Exercice introuvable")
  public Response getByExercise(@PathParam("id") Long exerciseId) {
    Objects.requireNonNull(exerciseId);
    logger.info("Fetching test cases for exercise ID: {}", exerciseId);

    var exercise = findExerciseOrThrow(exerciseId);
    var testCaseResponseDTOs = testCaseRepository.findByExercise(exercise).stream()
            .map(mapper::toDto)
            .toList();

    logger.info("Successfully retrieved {} test cases for exercise ID: {}", testCaseResponseDTOs.size(), exerciseId);
    return Response.ok(testCaseResponseDTOs).build();
  }

  // --- Private Helpers ---

  private Exercise findExerciseOrThrow(Long id) {
    return exerciseRepository.findById(id)
            .orElseThrow(() -> {
              logger.warn("Exercise not found with ID: {}", id);
              return new NotFoundException("Exercise not found with ID: " + id);
            });
  }
}