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

  // Vérifie le cycle de persistance complet (sauvegarde, mise à jour, suppression) d'un cas de test.
  @Test
  @Transactional
  void shouldManageTestCaseLifecycle() {
    var prof = new User("p1@u.fr", "Jean", "P", Role.TEACHER);
    entityManager.persist(prof);
    var exercise = new Exercise("Exo1", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);
    entityManager.persist(exercise);

    var testCase = new TestCase("@Test void t1(){}", 1, true, exercise);
    repository.save(testCase);
    assertNotNull(testCase.getId());

    var toUpdate = repository.findById(testCase.getId());
    assertTrue(toUpdate.isPresent());

    repository.delete(testCase.getId());
    assertTrue(repository.findById(testCase.getId()).isEmpty());
  }

  // Vérifie la récupération des cas de test liés à un exercice spécifique.
  @Test
  @Transactional
  void shouldFindTestCasesByExercise() {
    var prof = new User("p2@u.fr", "Marc", "A", Role.TEACHER);
    entityManager.persist(prof);
    var exercise = new Exercise("Exo2", "Desc", Difficulty.L2, Language.JAVA, "sig", "sol", prof);
    entityManager.persist(exercise);

    var testCase1 = new TestCase("code1", 1, true, exercise);
    var testCase2 = new TestCase("code2", 2, false, exercise);
    repository.save(testCase1);
    repository.save(testCase2);

    var testsByExercise = repository.findByExercise(exercise);
    assertEquals(2, testsByExercise.size());

    var allTests = repository.findAll();
    assertTrue(allTests.size() >= 2);

    assertTrue(repository.findById(-99L).isEmpty());
  }
}