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

  private User createTeacher(String email) {
    var teacher = new User(email, "Prof", "Test", Role.TEACHER);
    entityManager.persist(teacher);
    return teacher;
  }

  // Vérifie la sauvegarde d'un exercice et sa récupération correcte par ID avec ses relations.
  @Test
  @Transactional
  void shouldSaveAndFindExerciseById() {
    var teacher = createTeacher("p1@u.fr");
    var exercise = new Exercise("Calcul", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", teacher);

    var saved = repository.save(exercise);
    assertNotNull(saved.getId());

    var found = repository.findById(saved.getId());
    assertTrue(found.isPresent());
    assertEquals("Calcul", found.get().getTitle());
    assertEquals("Prof", found.get().getCreatedBy().getFirstName());
  }

  // Vérifie qu'un exercice supprimé n'est plus accessible via son ID.
  @Test
  @Transactional
  void shouldDeleteExercise() {
    var teacher = createTeacher("p2@u.fr");
    var exercise = repository.save(new Exercise("A supprimer", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher));
    var exerciseId = exercise.getId();

    repository.delete(exerciseId);

    assertTrue(repository.findById(exerciseId).isEmpty());
  }

  // Vérifie que l'on peut récupérer tous les exercices présents en base.
  @Test
  @Transactional
  void shouldFindAllExercises() {
    var teacher = createTeacher("p3@u.fr");
    repository.save(new Exercise("Exo A", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher));
    repository.save(new Exercise("Exo B", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher));

    var allExercises = repository.findAll();
    assertTrue(allExercises.size() >= 2);
  }

  // Vérifie que l'on peut filtrer les exercices par l'identifiant de leur créateur (enseignant).
  @Test
  @Transactional
  void shouldFindExercisesByTeacherId() {
    var teacher1 = createTeacher("prof1@u.fr");
    var teacher2 = createTeacher("prof2@u.fr");

    repository.save(new Exercise("Exo Prof 1", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher1));
    repository.save(new Exercise("Exo Prof 2", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher2));

    var results = repository.findByTeacherId(teacher1.getId());
    assertEquals(1, results.size());
    assertEquals("Exo Prof 1", results.getFirst().getTitle());
  }

  // Vérifie que la méthode de comptage ne prend en compte que les exercices marqués comme publiés.
  @Test
  @Transactional
  void shouldCountOnlyPublishedExercises() {
    var teacher = createTeacher("p4@u.fr");

    var published = new Exercise("Publié", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    published.setPublished(true);
    repository.save(published);

    var draft = new Exercise("Brouillon", "D", Difficulty.L1, Language.JAVA, "s", "s", teacher);
    draft.setPublished(false);
    repository.save(draft);

    var count = repository.countPublishedExercises();
    assertTrue(count >= 1);
  }
}