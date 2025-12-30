package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.dto.CreateUserDTO;
import fr.uge.aicodementor.dto.UserResponseDTO;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.MapperService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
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

import java.util.Map;
import java.util.Objects;

@Path("/users")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Users", description = "Gestion des utilisateurs")
// Justification: Classe injectée via CDI et utilisée par le framework JAX-RS
@SuppressWarnings("unused")
public class UserResource {

  private static final Logger logger = LoggerFactory.getLogger(UserResource.class);

  @Inject
  private UserRepository userRepository;

  @Inject
  private MapperService mapper;

  @POST
  @Transactional
  @Operation(summary = "Créer un nouvel utilisateur")
  @APIResponse(responseCode = "201", description = "Utilisateur créé avec succès", content = @Content(schema = @Schema(implementation = UserResponseDTO.class)))
  public Response createUser(CreateUserDTO createUserDTO) {
    Objects.requireNonNull(createUserDTO);
    logger.info("Attempting to create user with email: {}", createUserDTO.email());

    if (userRepository.findByEmail(createUserDTO.email()).isPresent()) {
      logger.warn("Tentative de création de doublon pour l'email: {}", createUserDTO.email());

      return Response.status(Response.Status.CONFLICT)
              .entity(Map.of("message", "Cet email est déjà associé à un compte."))
              .build();
    }

    var newUser = new User(
            createUserDTO.email(),
            createUserDTO.firstName(),
            createUserDTO.lastName(),
            createUserDTO.role()
    );

    var savedUser = userRepository.save(newUser);

    logger.info("User created successfully: {} ({})", savedUser.getEmail(), savedUser.getRole());
    return Response.status(Response.Status.CREATED)
            .entity(mapper.toDto(savedUser))
            .build();
  }

  @GET
  @Operation(summary = "Lister tous les utilisateurs")
  @APIResponse(responseCode = "200", description = "Liste des utilisateurs récupérée", content = @Content(schema = @Schema(implementation = UserResponseDTO.class)))
  public Response getAllUsers() {
    logger.info("Fetching all users");

    var userResponseDTOs = userRepository.findAll().stream()
            .map(mapper::toDto)
            .toList();

    return Response.ok(userResponseDTOs).build();
  }

  @DELETE
  @Path("/{id}")
  @Transactional
  @Operation(summary = "Supprimer un utilisateur")
  @APIResponse(responseCode = "204", description = "Utilisateur supprimé")
  @APIResponse(responseCode = "404", description = "Utilisateur introuvable")
  public Response deleteUser(@PathParam("id") Long id) {
    Objects.requireNonNull(id);
    logger.debug("Request to delete user with ID: {}", id);

    if (userRepository.findById(id).isEmpty()) {
      logger.warn("Delete failed: User not found with ID: {}", id);
      throw new NotFoundException("User not found with ID: " + id);
    }

    userRepository.deleteById(id);
    logger.info("User deleted successfully with ID: {}", id);
    return Response.noContent().build();
  }
}