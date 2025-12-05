package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class AnswerRepository {
  @PersistenceContext(unitName = "aicodementorPU")
  private EntityManager em;

  @Transactional
  public Answer save(Answer answer) {
    Objects.requireNonNull(answer);
    if (answer.getId() == null) {
      em.persist(answer);
      return answer;
    } else {
      return em.merge(answer);
    }
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(em::remove);
  }

  public Optional<Answer> findById(Long id) {
    Objects.requireNonNull(id);
    var answer = em.find(Answer.class, id);
    return Optional.ofNullable(answer);
  }

  public List<Answer> findAll() {
    return em.createQuery("SELECT e FROM Answer e", Answer.class)
      .getResultList();
  }

  public List<Answer> findByUser(User user) {
    Objects.requireNonNull(user);
    return em.createQuery("SELECT t FROM Answer t WHERE t.answeredBy = :user", Answer.class)
      .setParameter("user", user)
      .getResultList();
  }

  public Optional<Answer> findLatestByExerciseAndUser(Long exerciseId, Long userId) {
    Objects.requireNonNull(exerciseId);
    Objects.requireNonNull(userId);
    try {
      return Optional.of(em.createQuery(
          "SELECT a FROM Answer a WHERE a.exercise.id = :exId AND a.answeredBy.id = :userId ORDER BY a.answeredAt DESC", Answer.class)
        .setParameter("exId", exerciseId)
        .setParameter("userId", userId)
        .setMaxResults(1)
        .getSingleResult());
    } catch (NoResultException e) {
      return Optional.empty();
    }
  }
}