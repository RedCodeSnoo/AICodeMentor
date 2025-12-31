package fr.uge.aicodementor.resources;

import fr.uge.aicodementor.config.JacksonConfig;
import fr.uge.aicodementor.dto.CreateUserDTO;
import fr.uge.aicodementor.dto.UserResponseDTO;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.enums.Role;
import fr.uge.aicodementor.repository.UserRepository;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.MediaType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class UserResourceTest {

  @Inject
  private WebTarget target;
  @Inject
  private UserRepository userRepository;

  @BeforeEach
  void setup() {
    target.register(JacksonConfig.class);
  }

  // Vérifie la création d'un nouvel utilisateur via l'API.
  @Test
  void shouldCreateNewUser() {
    var createDto = new CreateUserDTO("new_user@u.fr", "Alice", "Doe", Role.STUDENT);

    try (var response = target.path("/api/users")
      .request(MediaType.APPLICATION_JSON)
      .post(Entity.json(createDto))) {

      assertEquals(201, response.getStatus());
      var userResponse = response.readEntity(UserResponseDTO.class);
      assertNotNull(userResponse);
      assertEquals("new_user@u.fr", userResponse.email());
    }
  }

  // Vérifie la récupération de la liste complète des utilisateurs.
  @Test
  void shouldRetrieveAllUsers() {
    var user = new User("list_user@u.fr", "Bob", "List", Role.TEACHER);
    userRepository.save(user);

    try (var response = target.path("/api/users")
      .request(MediaType.APPLICATION_JSON)
      .get()) {

      assertEquals(200, response.getStatus());
      var users = response.readEntity(new GenericType<List<UserResponseDTO>>() {});
      assertFalse(users.isEmpty());
      assertTrue(users.stream().anyMatch(u -> u.email().equals("list_user@u.fr")));
    }
  }

  // Vérifie la suppression d'un utilisateur existant.
  @Test
  void shouldDeleteUserById() {
    var user = new User("to_delete@u.fr", "John", "Delete", Role.STUDENT);
    userRepository.save(user);
    var userId = user.getId();

    try (var response = target.path("/api/users/" + userId)
      .request()
      .delete()) {

      assertEquals(204, response.getStatus()); // No Content
      assertTrue(userRepository.findById(userId).isEmpty());
    }
  }

  // Vérifie que la tentative de suppression d'un utilisateur inconnu renvoie 404.
  @Test
  void shouldReturnNotFoundWhenDeletingUnknownUser() {
    try (var response = target.path("/api/users/9999")
      .request()
      .delete()) {

      assertEquals(404, response.getStatus());
    }
  }
}