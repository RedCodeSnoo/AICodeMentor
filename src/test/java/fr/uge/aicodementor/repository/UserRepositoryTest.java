package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Role;
import fr.uge.aicodementor.entity.User;
import io.helidon.microprofile.tests.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class UserRepositoryTest {

  @Inject
  private UserRepository repository;

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

  @Test
  @Transactional
  void testUserLifecycle() {
    var user = new User("unique@uge.fr", "Alice", "Test", Role.STUDENT);
    var saved = repository.save(user);
    assertNotNull(saved.getId());

    var found = repository.findById(saved.getId());
    assertTrue(found.isPresent());
    assertEquals("unique@uge.fr", found.get().getEmail());

    repository.deleteById(saved.getId());
    assertTrue(repository.findById(saved.getId()).isEmpty());
  }

  @Test
  @Transactional
  void testFindAll() {
    repository.save(new User("user1@uge.fr", "U1", "T", Role.STUDENT));
    repository.save(new User("user2@uge.fr", "U2", "T", Role.TEACHER));

    var all = repository.findAll();
    assertTrue(all.size() >= 2);

    assertTrue(all.stream().anyMatch(u -> u.getEmail().equals("user1@uge.fr")));
  }

  @Test
  @Transactional
  void testDuplicateEmailConstraint() {
    var user1 = new User("duplicate@uge.fr", "Alice", "A", Role.STUDENT);
    repository.save(user1);

    var user2 = new User("duplicate@uge.fr", "Bob", "B", Role.STUDENT);

    assertThrows(PersistenceException.class, () -> {
      repository.save(user2);
      entityManager.flush();
    });
  }
}