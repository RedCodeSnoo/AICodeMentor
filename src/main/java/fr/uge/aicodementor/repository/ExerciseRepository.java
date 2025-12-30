package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class ExerciseRepository {
  private static final Logger logger = LoggerFactory.getLogger(ExerciseRepository.class);

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  @Transactional
  public Exercise save(Exercise exercise) {
    Objects.requireNonNull(exercise);
    if (exercise.getId() == null) {
      logger.debug("Persistance d'un nouvel exercice : {}", exercise.getTitle());
      entityManager.persist(exercise);
      return exercise;
    }
    logger.debug("Mise a jour de l'exercice ID: {}", exercise.getId());
    return entityManager.merge(exercise);
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    logger.debug("Suppression de l'exercice ID: {}", id);
    findById(id).ifPresent(entityManager::remove);
  }

  public Optional<Exercise> findById(Long id) {
    Objects.requireNonNull(id);
    logger.trace("Recherche exercice par ID: {}", id);
    try {
      return Optional.of(entityManager.createQuery("""
                      SELECT e
                      FROM Exercise e
                      LEFT JOIN FETCH e.concepts
                      LEFT JOIN FETCH e.createdBy
                      WHERE e.id = :id
                      """, Exercise.class)
              .setParameter("id", id)
              .getSingleResult());
    } catch (NoResultException e) {
      return Optional.empty();
    }
  }

  public List<Exercise> findAll() {
    logger.trace("Requete findAll sur les exercices");
    return entityManager.createQuery("""
                    SELECT DISTINCT e
                    FROM Exercise e
                    LEFT JOIN FETCH e.concepts
                    LEFT JOIN FETCH e.createdBy
                    ORDER BY e.createdAt DESC
                    """, Exercise.class)
            .getResultList();
  }

  public List<Exercise> findByTeacherId(Long teacherId) {
    Objects.requireNonNull(teacherId);
    logger.trace("Recherche des exercices du professeur ID: {}", teacherId);
    return entityManager.createQuery("""
                    SELECT DISTINCT e
                    FROM Exercise e
                    LEFT JOIN FETCH e.concepts
                    LEFT JOIN FETCH e.createdBy
                    WHERE e.createdBy.id = :tid
                    ORDER BY e.createdAt DESC
                    """, Exercise.class)
            .setParameter("tid", teacherId)
            .getResultList();
  }

  public long countPublishedExercises() {
    logger.trace("Comptage des exercices publies");
    return entityManager.createQuery("SELECT COUNT(e) FROM Exercise e WHERE e.published = true", Long.class)
            .getSingleResult();
  }
}