package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class TestCaseRepository {
  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager em;

  @Transactional
  public TestCase save(TestCase tc) {
    Objects.requireNonNull(tc);
    if (tc.getId() == null) {
      em.persist(tc);
      return tc;
    } else {
      return em.merge(tc);
    }
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(em::remove);
  }

  public Optional<TestCase> findById(Long id) {
    Objects.requireNonNull(id);
    var tc = em.find(TestCase.class, id);
    return Optional.ofNullable(tc);
  }

  public List<TestCase> findAll() {
    return em.createQuery("SELECT e FROM TestCase e", TestCase.class)
      .getResultList();
  }

  public List<TestCase> findByExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    return em.createQuery("SELECT t FROM TestCase t WHERE t.exercise = :exercise", TestCase.class)
      .setParameter("exercise", exercise)
      .getResultList();
  }

  @Transactional
  public void updateJunitCode(Long id, String newCode) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(newCode);
    em.createQuery("UPDATE TestCase t SET t.junitCode = :code WHERE t.id = :id")
      .setParameter("code", newCode)
      .setParameter("id", id)
      .executeUpdate();
  }

}
