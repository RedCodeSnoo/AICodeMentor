package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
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
public class ExerciseRepositoryTest {

  @Inject
  private ExerciseRepository repository;

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

  // --- Helper interne ---
  private User createTeacher(String email) {
    var prof = new User(email, "Prof", "Test", Role.TEACHER);
    entityManager.persist(prof);
    return prof;
  }

  @Test
  @Transactional
  void testSaveAndFindById() {
    var prof = createTeacher("p1@u.fr");
    var exo = new Exercise("Calcul", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", prof);

    var saved = repository.save(exo); // Test save
    assertNotNull(saved.getId());

    var found = repository.findById(saved.getId()); // Test findById
    assertTrue(found.isPresent());
    assertEquals("Calcul", found.get().getTitle());
    assertEquals("Prof", found.get().getCreatedBy().getFirstName());
  }

  @Test
  @Transactional
  void testDelete() {
    var prof = createTeacher("p2@u.fr");
    var exo = repository.save(new Exercise("A supprimer", "D", Difficulty.L1, Language.JAVA, "s", "s", prof));
    var id = exo.getId();

    repository.delete(id);

    assertTrue(repository.findById(id).isEmpty());
  }

  @Test
  @Transactional
  void testFindAll() {
    var prof = createTeacher("p3@u.fr");
    repository.save(new Exercise("Exo A", "D", Difficulty.L1, Language.JAVA, "s", "s", prof));
    repository.save(new Exercise("Exo B", "D", Difficulty.L1, Language.JAVA, "s", "s", prof));

    var all = repository.findAll();
    assertTrue(all.size() >= 2);
  }

  @Test
  @Transactional
  void testFindByTeacherId() {
    var prof1 = createTeacher("prof1@u.fr");
    var prof2 = createTeacher("prof2@u.fr");

    repository.save(new Exercise("Exo Prof 1", "D", Difficulty.L1, Language.JAVA, "s", "s", prof1));
    repository.save(new Exercise("Exo Prof 2", "D", Difficulty.L1, Language.JAVA, "s", "s", prof2));

    var results = repository.findByTeacherId(prof1.getId());
    assertEquals(1, results.size());
    assertEquals("Exo Prof 1", results.getFirst().getTitle());
  }

  @Test
  @Transactional
  void testCountPublishedExercises() {
    var prof = createTeacher("p4@u.fr");

    var e1 = new Exercise("Publié", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    e1.setPublished(true);
    repository.save(e1);

    var e2 = new Exercise("Brouillon", "D", Difficulty.L1, Language.JAVA, "s", "s", prof);
    e2.setPublished(false);
    repository.save(e2);

    var count = repository.countPublishedExercises();
    assertTrue(count >= 1);
  }
}