package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.entity.User;
import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
public class TestCaseRepositoryTest {

  @Inject
  private TestCaseRepository repository;

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

  @Test
  @Transactional
  void testPersistenceLifecycle() {
    var prof = new User("p1@u.fr", "Jean", "P", Role.TEACHER);
    entityManager.persist(prof);
    var exo = new Exercise("Exo1", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    entityManager.persist(exo);

    var tc = new TestCase("@Test void t1(){}", 1, true, exo);
    repository.save(tc);
    assertNotNull(tc.getId());

    var toUpdate = repository.findById(tc.getId());
    assertTrue(toUpdate.isPresent());

    repository.delete(tc.getId());
    assertTrue(repository.findById(tc.getId()).isEmpty());
  }

  @Test
  @Transactional
  void testSearchAndCollections() {
    var prof = new User("p2@u.fr", "Marc", "A", Role.TEACHER);
    entityManager.persist(prof);
    var exo = new Exercise("Exo2", "Desc", Difficulty.L2, Language.JAVA, "sig", "sol", prof);
    entityManager.persist(exo);

    var tc1 = new TestCase("code1", 1, true, exo);
    var tc2 = new TestCase("code2", 2, false, exo);
    repository.save(tc1);
    repository.save(tc2);

    var byExo = repository.findByExercise(exo);
    assertEquals(2, byExo.size());

    var all = repository.findAll();
    assertTrue(all.size() >= 2);

    assertTrue(repository.findById(-99L).isEmpty());
  }
}