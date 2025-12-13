package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateUserDTO;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.List;
import java.util.Objects;

@Path("/api/users")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {

  @Inject
  private UserRepository userRepository;

  @POST
  @Operation(summary = "Créer un nouvel utilisateur", description = "Crée un nouvel utilisateur (étudiant ou enseignant)")
  public Response createUser(
    @RequestBody(description = "Données du nouvel utilisateur", required = true)
    CreateUserDTO dto
  ) {
    Objects.requireNonNull(dto);
    try {
      var newUser = new User(dto.email(), dto.firstName(), dto.lastName(), dto.role());
      var savedUser = userRepository.save(newUser);
      return Response.status(Response.Status.CREATED).entity(savedUser).build();

    } catch (PersistenceException e) {
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
        .entity("{\"message\":\"Erreur lors de l’ajout : " + e.getMessage() + "\"}")
        .type(MediaType.APPLICATION_JSON)
        .build();
    }
  }

  @GET
  @Path("/{id}")
  @Operation(summary = "Trouver un utilisateur par ID", description = "Récupère les détails d'un utilisateur par son ID.")
  public Response getUserById(
    @Parameter(description = "ID de l'utilisateur à rechercher", required = true)
    @PathParam("id") Long id
  ) {
    Objects.requireNonNull(id);
    var user = userRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Utilisateur non trouvé avec l'ID: " + id));
    return Response.ok(user).build();
  }

  @GET
  @Operation(summary = "Lister tous les utilisateurs", description = "Retourne la liste de tous les utilisateurs (étudiants et enseignants).")
  public Response getAllUsers() {
    var users = userRepository.findAll();
    return Response.ok(users).build();
  }

  @DELETE
  @Path("/{id}")
  @Operation(summary = "Supprimer un utilisateur", description = "Supprime un utilisateur existant par son ID.")
  public Response deleteUser(
    @Parameter(description = "ID de l'utilisateur à supprimer", required = true)
    @PathParam("id") Long id
  ) {
    Objects.requireNonNull(id);
    if (userRepository.findById(id).isEmpty()) {
      throw new NotFoundException("Utilisateur non trouvé avec l'ID: " + id);
    }

    try {
      userRepository.deleteById(id);
      return Response.noContent().build();
    } catch (PersistenceException e) {
      return Response.status(Response.Status.CONFLICT)
        .entity("{\"message\":\"Impossible de supprimer : cet utilisateur a des données liées (réponses, exercices).\"}")
        .build();
    }
  }

}