package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.enums.Role;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class UserRepositoryTest {

  @Inject
  private UserRepository repository;

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

  // Vérifie le cycle de vie complet d'un utilisateur : création, recherche par ID et suppression.
  @Test
  @Transactional
  void shouldManageUserLifecycle() {
    var user = new User("unique@uge.fr", "Alice", "Test", Role.STUDENT);
    var saved = repository.save(user);
    assertNotNull(saved.getId());

    var found = repository.findById(saved.getId());
    assertTrue(found.isPresent());
    assertEquals("unique@uge.fr", found.get().getEmail());

    repository.deleteById(saved.getId());
    assertTrue(repository.findById(saved.getId()).isEmpty());
  }

  // Vérifie que l'on peut récupérer la liste de tous les utilisateurs enregistrés.
  @Test
  @Transactional
  void shouldFindAllUsers() {
    repository.save(new User("user1@uge.fr", "U1", "T", Role.STUDENT));
    repository.save(new User("user2@uge.fr", "U2", "T", Role.TEACHER));

    var allUsers = repository.findAll();
    assertTrue(allUsers.size() >= 2);

    assertTrue(allUsers.stream().anyMatch(u -> u.getEmail().equals("user1@uge.fr")));
  }

  // Vérifie que la base de données lève une exception si on tente de créer deux utilisateurs avec le même email.
  @Test
  @Transactional
  void shouldThrowExceptionOnDuplicateEmail() {
    var user1 = new User("duplicate@uge.fr", "Alice", "A", Role.STUDENT);
    repository.save(user1);

    var user2 = new User("duplicate@uge.fr", "Bob", "B", Role.STUDENT);

    assertThrows(PersistenceException.class, () -> {
      repository.save(user2);
      entityManager.flush();
    });
  }
}