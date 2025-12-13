package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateUserDTO;
import fr.uge.aicodementor.dto.UserResponseDTO;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.Objects;
import java.util.stream.Collectors;

@Path("/api/users")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {

  @Inject
  private UserRepository userRepository;

  @POST
  @Operation(summary = "Créer un nouvel utilisateur")
  public Response createUser(@RequestBody CreateUserDTO dto) {
    Objects.requireNonNull(dto);
    try {
      var newUser = new User(dto.email(), dto.firstName(), dto.lastName(), dto.role());
      var savedUser = userRepository.save(newUser);
      return Response.status(Response.Status.CREATED)
        .entity(UserResponseDTO.fromEntity(savedUser))
        .build();
    } catch (PersistenceException e) {
      if (e.getMessage() != null && e.getMessage().contains("ConstraintViolationException")) {
        return Response.status(Response.Status.CONFLICT)
          .entity("{\"message\":\"Cet email est déjà utilisé.\"}")
          .build();
      }
      return Response.status(Response.Status.CONFLICT)
        .entity("{\"message\":\"Erreur : cet email existe probablement déjà.\"}")
        .build();
    }
  }

  @GET
  @Path("/{id}")
  @Operation(summary = "Trouver un utilisateur par ID")
  public Response getUserById(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    return userRepository.findById(id)
      .map(UserResponseDTO::fromEntity)
      .map(dto -> Response.ok(dto).build())
      .orElseThrow(() -> new NotFoundException("Utilisateur non trouvé avec l'ID: " + id));
  }

  @GET
  @Operation(summary = "Lister tous les utilisateurs")
  public Response getAllUsers() {
    var dtos = userRepository.findAll().stream()
      .map(UserResponseDTO::fromEntity)
      .collect(Collectors.toList());
    return Response.ok(dtos).build();
  }

  @DELETE
  @Path("/{id}")
  @Operation(summary = "Supprimer un utilisateur")
  public Response deleteUser(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    if (userRepository.findById(id).isEmpty()) {
      throw new NotFoundException("Utilisateur non trouvé avec l'ID: " + id);
    }
    try {
      userRepository.deleteById(id);
      return Response.noContent().build();
    } catch (PersistenceException e) {
      return Response.status(Response.Status.CONFLICT)
        .entity("{\"message\":\"Impossible de supprimer : cet utilisateur a des données liées.\"}")
        .build();
    }
  }
}