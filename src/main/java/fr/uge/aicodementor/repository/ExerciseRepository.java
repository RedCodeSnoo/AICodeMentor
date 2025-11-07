package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.User;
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
  private EntityManager em;

  public Exercise save(Exercise ex) {
    Objects.requireNonNull(ex);
    em.persist(ex);
    return ex;
  }

  public Optional<Exercise> findById(Long id) {
    var ex = em.find(Exercise.class, id);
    return Optional.ofNullable(ex);
  }

  public List<Exercise> findAll() {
    return em.createQuery("SELECT e FROM Exercise e", Exercise.class)
      .getResultList();
  }

  public void delete(Long id) {
    findById(id).ifPresent(em::remove);
  }

}
