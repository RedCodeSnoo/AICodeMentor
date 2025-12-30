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

  // --- Helpers pour créer les dépendances rapidement dans les tests ---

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
    var exo = new Exercise(title, "Desc", diff, lang, "sig()", "code", prof);
    exo.setPublished(true);
    entityManager.persist(exo);
    return exo;
  }

  // --- TESTS ---

  @Test
  @Transactional
  void testSaveAndFindById() {
    var s = createStudent("s1@u.fr");
    var e = createExercise(createProf("p1@u.fr"), "Exo1", Difficulty.L1, Language.JAVA);

    var answer = new Answer("code", "SUCCESS", "Feedback", s, e);
    var saved = repository.save(answer);

    assertNotNull(saved.getId());
    var found = repository.findById(saved.getId());
    assertTrue(found.isPresent());
    assertEquals("code", found.get().getCode());
  }

  @Test
  @Transactional
  void testDelete() {
    var s = createStudent("s2@u.fr");
    var e = createExercise(createProf("p2@u.fr"), "Exo2", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("code", "SUCCESS", "FB", s, e));
    var id = answer.getId();

    repository.delete(id);

    assertTrue(repository.findById(id).isEmpty());
  }

  @Test
  @Transactional
  void testFindAll() {
    var s = createStudent("s3@u.fr");
    var e = createExercise(createProf("p3@u.fr"), "Exo3", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c1", "SUCCESS", "FB", s, e));
    repository.save(new Answer("c2", "SUCCESS", "FB", s, e));

    var all = repository.findAll();
    assertTrue(all.size() >= 2);
  }

  @Test
  @Transactional
  void testSaveHint() {
    var s = createStudent("s4@u.fr");
    var e = createExercise(createProf("p4@u.fr"), "Exo4", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("code", "SUCCESS", "FB", s, e));

    var tc = new TestCase("junit", 1, true, e);
    entityManager.persist(tc);

    var res = new AnswerResult(true, "msg", "old hint", 10, tc, answer);
    entityManager.persist(res);

    repository.saveHint(res.getId(), "new hint");

    entityManager.clear();
    var updated = entityManager.find(AnswerResult.class, res.getId());
    assertEquals("new hint", updated.getHint());
  }

  @Test
  @Transactional
  void testFindLatestByExerciseAndUser() {
    var s = createStudent("s5@u.fr");
    var e = createExercise(createProf("p5@u.fr"), "Exo5", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("v1", "FAILED", "FB", s, e));
    repository.save(new Answer("v2", "SUCCESS", "FB", s, e));

    var latest = repository.findLatestByExerciseAndUser(e.getId(), s.getId());
    assertTrue(latest.isPresent());
    assertEquals("v2", latest.get().getCode());
  }

  @Test
  @Transactional
  void testCountByUserId() {
    var s = createStudent("s6@u.fr");
    var e = createExercise(createProf("p6@u.fr"), "Exo6", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c1", "SUCCESS", "FB", s, e));
    repository.save(new Answer("c2", "SUCCESS", "FB", s, e));

    assertEquals(2L, repository.countByUserId(s.getId()));
  }

  @Test
  @Transactional
  void testCountDistinctExercisesSolvedByUser() {
    var s = createStudent("s7@u.fr");
    var p = createProf("p7@u.fr");
    var e1 = createExercise(p, "Exo7-1", Difficulty.L1, Language.JAVA);
    var e2 = createExercise(p, "Exo7-2", Difficulty.L1, Language.JAVA);

    repository.save(new Answer("c", "SUCCESS", "FB", s, e1));
    repository.save(new Answer("c", "SUCCESS", "FB", s, e1)); // Doublon sur le même exo
    repository.save(new Answer("c", "SUCCESS", "FB", s, e2));

    assertEquals(2L, repository.countDistinctExercisesSolvedByUser(s.getId()));
  }

  @Test
  @Transactional
  void testCountSolvedByDifficulty() {
    var s = createStudent("s8@u.fr");
    var e = createExercise(createProf("p8@u.fr"), "Exo8", Difficulty.L3, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", s, e));

    var stats = repository.countSolvedByDifficulty(s.getId());
    assertEquals(1L, stats.get("L3"));
  }

  @Test
  @Transactional
  void testCountSolvedByLanguage() {
    var s = createStudent("s9@u.fr");
    var e = createExercise(createProf("p9@u.fr"), "Exo9", Difficulty.L1, Language.JAVASCRIPT);
    repository.save(new Answer("c", "SUCCESS", "FB", s, e));

    var stats = repository.countSolvedByLanguage(s.getId());
    assertEquals(1L, stats.get("JAVASCRIPT"));
  }

  @Test
  @Transactional
  void testCountTotalAttemptsForSolvedExercises() {
    var s = createStudent("s10@u.fr");
    var e = createExercise(createProf("p10@u.fr"), "Exo10", Difficulty.L1, Language.JAVA);

    repository.save(new Answer("v1", "FAILED", "FB", s, e));
    repository.save(new Answer("v2", "SUCCESS", "FB", s, e));

    assertEquals(2L, repository.countTotalAttemptsForSolvedExercises(s.getId()));
  }

  @Test
  @Transactional
  void testFindActivityDates() {
    var s = createStudent("s11@u.fr");
    var e = createExercise(createProf("p11@u.fr"), "Exo11", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", s, e));

    var dates = repository.findActivityDates(s.getId());
    assertFalse(dates.isEmpty());
  }

  @Test
  @Transactional
  void testCountHintsUsedByUser() {
    var s = createStudent("s12@u.fr");
    var e = createExercise(createProf("p12@u.fr"), "Exo12", Difficulty.L1, Language.JAVA);
    var answer = repository.save(new Answer("c", "SUCCESS", "FB", s, e));

    var tc = new TestCase("jt", 1, true, e);
    entityManager.persist(tc);

    var result = new AnswerResult(true, "m", "Indice utile", 10, tc, answer);
    answer.internalAddResult(result);
    entityManager.persist(result);

    assertEquals(1L, repository.countHintsUsedByUser(s.getId()));
  }

  @Test
  @Transactional
  void testFindSolvedExerciseIdsByUser() {
    var s = createStudent("s13@u.fr");
    var e = createExercise(createProf("p13@u.fr"), "Exo13", Difficulty.L1, Language.JAVA);
    repository.save(new Answer("c", "SUCCESS", "FB", s, e));

    var ids = repository.findSolvedExerciseIdsByUser(s.getId());
    assertTrue(ids.contains(e.getId()));
  }
}