package fr.uge.aicodementor.resource;

import fr.uge.aicodementor.dto.CreateUserDTO;
import fr.uge.aicodementor.dto.UserResponseDTO;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;

import java.util.Objects;

@Path("/api/users")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
public class UserResource {

  @Inject
  private UserRepository userRepository;

  @POST
  @Operation(summary = "Créer un nouvel utilisateur")
  public Response createUser(CreateUserDTO dto) {
    Objects.requireNonNull(dto);
    var newUser = new User(dto.email(), dto.firstName(), dto.lastName(), dto.role());
    var savedUser = userRepository.save(newUser);

    return Response.status(Response.Status.CREATED)
      .entity(UserResponseDTO.fromEntity(savedUser))
      .build();
  }

  @GET
  @Operation(summary = "Lister tous les utilisateurs")
  public Response getAllUsers() {
    var dtos = userRepository.findAll().stream()
      .map(UserResponseDTO::fromEntity)
      .toList();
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
    userRepository.deleteById(id);
    return Response.noContent().build();
  }
}