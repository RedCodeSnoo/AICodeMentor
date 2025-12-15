package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class ExerciseRepository {

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  @Transactional
  public Exercise save(Exercise ex) {
    Objects.requireNonNull(ex);
    if (ex.getId() == null) {
      entityManager.persist(ex);
      return ex;
    } else {
      return entityManager.merge(ex);
    }
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(entityManager::remove);
  }

  public Optional<Exercise> findById(Long id) {
    Objects.requireNonNull(id);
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
    } catch (jakarta.persistence.NoResultException e) {
      return Optional.empty();
    }
  }

  public List<Exercise> findAll() {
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
    return entityManager.createQuery("SELECT COUNT(e) FROM Exercise e WHERE e.published = true", Long.class)
      .getSingleResult();
  }
}