package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class TestCaseRepository {
  private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(TestCaseRepository.class);

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  @Transactional
  public TestCase save(TestCase tc) {
    Objects.requireNonNull(tc);
    if (tc.getId() == null) {
      logger.debug("Persistance d'un nouveau test pour l'exercice ID: {}", tc.getExercise().getId());
      entityManager.persist(tc);
      return tc;
    } else {
      logger.debug("Mise a jour du test ID: {}", tc.getId());
      return entityManager.merge(tc);
    }
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    logger.debug("Suppression du test ID: {}", id);
    findById(id).ifPresent(entityManager::remove);
  }

  public Optional<TestCase> findById(Long id) {
    Objects.requireNonNull(id);
    logger.trace("Recherche du test par ID: {}", id);
    var tc = entityManager.find(TestCase.class, id);
    return Optional.ofNullable(tc);
  }

  public List<TestCase> findAll() {
    logger.trace("Requete findAll sur les tests");
    return entityManager.createQuery("SELECT e FROM TestCase e", TestCase.class)
      .getResultList();
  }

  public List<TestCase> findByExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    logger.trace("Recherche des tests pour l'exercice : {}", exercise.getTitle());
    return entityManager.createQuery("SELECT t FROM TestCase t WHERE t.exercise = :exercise", TestCase.class)
      .setParameter("exercise", exercise)
      .getResultList();
  }

  @Transactional
  public void updateJunitCode(Long id, String newCode) {
    Objects.requireNonNull(id);
    Objects.requireNonNull(newCode);
    entityManager.createQuery("UPDATE TestCase t SET t.junitCode = :code WHERE t.id = :id")
      .setParameter("code", newCode)
      .setParameter("id", id)
      .executeUpdate();
    logger.debug("Mise a jour executee du code JUnit pour le test ID: {}", id);
  }
}