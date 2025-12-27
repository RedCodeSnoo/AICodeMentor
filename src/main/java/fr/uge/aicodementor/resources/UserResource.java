package fr.uge.aicodementor.resources;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

@Path("/users")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Classe et champs gérés par le conteneur CDI/JAX-RS
public class UserResource {
  private static final Logger logger = LoggerFactory.getLogger(UserResource.class);

  @Inject
  private UserRepository userRepository;

  @POST
  @Operation(summary = "Créer un nouvel utilisateur")
  public Response createUser(CreateUserDTO dto) {
    Objects.requireNonNull(dto);
    logger.info("Tentative de creation utilisateur pour : {}", dto.email());
    var newUser = new User(dto.email(), dto.firstName(), dto.lastName(), dto.role());
    var savedUser = userRepository.save(newUser);

    logger.info("Nouvel utilisateur cree : {} ({})", savedUser.getEmail(), savedUser.getRole());
    return Response.status(Response.Status.CREATED)
      .entity(UserResponseDTO.fromEntity(savedUser))
      .build();
  }

  @GET
  @Operation(summary = "Lister tous les utilisateurs")
  public Response getAllUsers() {
    logger.info("Recuperation de la liste des utilisateurs");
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
    logger.debug("Demande de suppression utilisateur ID: {}", id);
    if (userRepository.findById(id).isEmpty()) {
      logger.warn("Echec suppression : Utilisateur introuvable ID: {}", id);
      throw new NotFoundException("Utilisateur non trouvé avec l'ID: " + id);
    }
    userRepository.deleteById(id);
    logger.info("Suppression de l'utilisateur ID: {}", id);
    return Response.noContent().build();
  }
}