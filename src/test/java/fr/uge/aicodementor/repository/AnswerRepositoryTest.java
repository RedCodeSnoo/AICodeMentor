package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.*;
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
public class AnswerRepositoryTest {

  @Inject
  private AnswerRepository repository;

  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager entityManager;

  private User createStudent(String email) {
    var user = new User(email, "First", "Last", Role.STUDENT);
    entityManager.persist(user);
    return user;
  }

  private User createProf(String email) {
    var user = new User(email, "Prof", "X", Role.TEACHER);
    entityManager.persist(user);
    return user;
  }

  private Exercise createExercise(User prof, String title, Difficulty diff, Language lang) {
    var exercise = new Exercise(title, "Desc", diff, lang, "sig()", "code", prof);
    exercise.setPublished(true);
    entityManager.persist(exercise);
    return exercise;
  }

  // Vérifie la sauvegarde d'une réponse et sa récupération correcte par ID.
  @Test
  @Transactional
  void shouldSaveAndFindAnswerById() {
    var student = createStudent("s1@u.fr");
    var exercise = createExercise(createProf("p1@u.fr"), "Exo1", Difficulty.L1, Language.JAVA);

    var answer = new Answer("code", "SUCCESS", "Feedback", student, exercise);
    var saved = repository.save(answer);

    assertNotNull(saved.getId());
    var found = repository.findById(saved.getId());
    assertTrue(found.isPresent());
    assertEquals("code", found.get().getCode());
  }

  // Vérifie la suppression d'une réponse de la base de données.
  @Test
  @Transactional
  void shouldDeleteAnswer() {
    var student = createStudent("s2@u.fr");
    var exercise = createExercise(createProf("p2@u.fr"), "Exo2", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("code", "SUCCESS", "FB", student, exercise));
    var answerId = answer.getId();

    repository.delete(answerId);

    assertTrue(repository.findById(answerId).isEmpty());
  }

  // Vérifie que l'on peut récupérer toutes les réponses enregistrées.
  @Test
  @Transactional
  void shouldFindAllAnswers() {
    var student = createStudent("s3@u.fr");
    var exercise = createExercise(createProf("p3@u.fr"), "Exo3", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c1", "SUCCESS", "FB", student, exercise));
    repository.save(new Answer("c2", "SUCCESS", "FB", student, exercise));

    var allAnswers = repository.findAll();
    assertTrue(allAnswers.size() >= 2);
  }

  // Vérifie que la mise à jour d'un indice (hint) sur un résultat de réponse est bien persistée.
  @Test
  @Transactional
  void shouldUpdateHintForAnswerResult() {
    var student = createStudent("s4@u.fr");
    var exercise = createExercise(createProf("p4@u.fr"), "Exo4", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("code", "SUCCESS", "FB", student, exercise));

    var testCase = new TestCase("junit", 1, true, exercise);
    entityManager.persist(testCase);

    var result = new AnswerResult(true, "msg", "old hint", 10, testCase, answer);
    entityManager.persist(result);

    repository.saveHint(result.getId(), "new hint");

    entityManager.clear();
    var updatedResult = entityManager.find(AnswerResult.class, result.getId());
    assertEquals("new hint", updatedResult.getHint());
  }

  // Vérifie la récupération de la dernière réponse soumise par un étudiant pour un exercice donné.
  @Test
  @Transactional
  void shouldFindLatestAnswerByExerciseAndUser() {
    var student = createStudent("s5@u.fr");
    var exercise = createExercise(createProf("p5@u.fr"), "Exo5", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("v1", "FAILED", "FB", student, exercise));
    repository.save(new Answer("v2", "SUCCESS", "FB", student, exercise));

    var latest = repository.findLatestByExerciseAndUser(exercise.getId(), student.getId());
    assertTrue(latest.isPresent());
    assertEquals("v2", latest.get().getCode());
  }

  // Vérifie le comptage total des réponses soumises par un utilisateur.
  @Test
  @Transactional
  void shouldCountAnswersByUser() {
    var student = createStudent("s6@u.fr");
    var exercise = createExercise(createProf("p6@u.fr"), "Exo6", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c1", "SUCCESS", "FB", student, exercise));
    repository.save(new Answer("c2", "SUCCESS", "FB", student, exercise));

    assertEquals(2L, repository.countByUserId(student.getId()));
  }

  // Vérifie le comptage des exercices uniques résolus (status SUCCESS) par un utilisateur.
  @Test
  @Transactional
  void shouldCountDistinctSolvedExercisesByUser() {
    var student = createStudent("s7@u.fr");
    var prof = createProf("p7@u.fr");
    var exercise1 = createExercise(prof, "Exo7-1", Difficulty.L1, Language.JAVA);
    var exercise2 = createExercise(prof, "Exo7-2", Difficulty.L1, Language.JAVA);

    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise1));
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise1)); // Doublon, ne doit pas compter double
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise2));

    assertEquals(2L, repository.countDistinctExercisesSolvedByUser(student.getId()));
  }

  // Vérifie l'agrégation des exercices résolus par difficulté.
  @Test
  @Transactional
  void shouldCountSolvedExercisesByDifficulty() {
    var student = createStudent("s8@u.fr");
    var exercise = createExercise(createProf("p8@u.fr"), "Exo8", Difficulty.L3, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise));

    var stats = repository.countSolvedByDifficulty(student.getId());
    assertEquals(1L, stats.get("L3"));
  }

  // Vérifie l'agrégation des exercices résolus par langage.
  @Test
  @Transactional
  void shouldCountSolvedExercisesByLanguage() {
    var student = createStudent("s9@u.fr");
    var exercise = createExercise(createProf("p9@u.fr"), "Exo9", Difficulty.L1, Language.JAVASCRIPT);
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise));

    var stats = repository.countSolvedByLanguage(student.getId());
    assertEquals(1L, stats.get("JAVASCRIPT"));
  }

  // Vérifie le calcul du nombre total de tentatives pour les exercices qui ont finalement été résolus.
  @Test
  @Transactional
  void shouldCountTotalAttemptsForSolvedExercises() {
    var student = createStudent("s10@u.fr");
    var exercise = createExercise(createProf("p10@u.fr"), "Exo10", Difficulty.L1, Language.JAVA);

    repository.save(new Answer("v1", "FAILED", "FB", student, exercise));
    repository.save(new Answer("v2", "SUCCESS", "FB", student, exercise));

    assertEquals(2L, repository.countTotalAttemptsForSolvedExercises(student.getId()));
  }

  // Vérifie la récupération des dates d'activité (jours où une réponse a été soumise).
  @Test
  @Transactional
  void shouldFindActivityDatesForUser() {
    var student = createStudent("s11@u.fr");
    var exercise = createExercise(createProf("p11@u.fr"), "Exo11", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise));

    var dates = repository.findActivityDates(student.getId());
    assertFalse(dates.isEmpty());
  }

  // Vérifie le comptage du nombre d'indices utilisés (hint non null) par un utilisateur.
  @Test
  @Transactional
  void shouldCountHintsUsedByUser() {
    var student = createStudent("s12@u.fr");
    var exercise = createExercise(createProf("p12@u.fr"), "Exo12", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("c", "SUCCESS", "FB", student, exercise));

    var testCase = new TestCase("jt", 1, true, exercise);
    entityManager.persist(testCase);

    var result = new AnswerResult(true, "m", "Indice utile", 10, testCase, answer);
    answer.internalAddResult(result);
    entityManager.persist(result);

    assertEquals(1L, repository.countHintsUsedByUser(student.getId()));
  }

  // Vérifie la récupération de la liste des IDs des exercices résolus par l'utilisateur.
  @Test
  @Transactional
  void shouldFindSolvedExerciseIdsByUser() {
    var student = createStudent("s13@u.fr");
    var exercise = createExercise(createProf("p13@u.fr"), "Exo13", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", student, exercise));

    var solvedIds = repository.findSolvedExerciseIdsByUser(student.getId());
    assertTrue(solvedIds.contains(exercise.getId()));
  }
}