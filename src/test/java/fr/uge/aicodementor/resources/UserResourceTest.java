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
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class UserResourceTest {

  @SuppressWarnings("CdiInjectionPointsInspection")
  @Inject
  private WebTarget target;

  @Inject
  private UserRepository userRepository;

  @BeforeEach
  void setup() {
    target.register(JacksonConfig.class);
  }

  @Test
  void testCreateUser() {
    var dto = new CreateUserDTO("new_user@u.fr", "Alice", "Doe", Role.STUDENT);

    try (var response = target.path("/api/users")
            .request(MediaType.APPLICATION_JSON)
            .post(Entity.json(dto))) {

      assertEquals(201, response.getStatus());
      var result = response.readEntity(UserResponseDTO.class);
      assertNotNull(result);
      assertEquals("new_user@u.fr", result.email());
    }
  }

  @Test
  void testGetAllUsers() {
    var user = new User("list_user@u.fr", "Bob", "List", Role.TEACHER);
    userRepository.save(user);

    try (var response = target.path("/api/users")
            .request(MediaType.APPLICATION_JSON)
            .get()) {

      assertEquals(200, response.getStatus());
      var list = response.readEntity(new GenericType<List<UserResponseDTO>>() {
      });
      assertFalse(list.isEmpty());
      assertTrue(list.stream().anyMatch(u -> u.email().equals("list_user@u.fr")));
    }
  }

  @Test
  void testDeleteUser() {
    var user = new User("to_delete@u.fr", "John", "Delete", Role.STUDENT);
    userRepository.save(user);
    var id = user.getId();

    try (var response = target.path("/api/users/" + id)
            .request()
            .delete()) {

      assertEquals(204, response.getStatus()); // No Content
      assertTrue(userRepository.findById(id).isEmpty());
    }
  }

  @Test
  void testDeleteUserNotFound() {
    // ACTION : Suppression d'un utilisateur inexistant
    try (Response response = target.path("/api/users/9999")
            .request()
            .delete()) {

      // ASSERT : Doit renvoyer 404 comme défini dans UserResource
      assertEquals(404, response.getStatus());
    }
  }
}