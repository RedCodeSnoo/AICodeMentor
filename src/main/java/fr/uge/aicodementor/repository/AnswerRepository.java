package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Answer;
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
    findById(id).ifPresent(em::remove);
  }

  public Optional<Answer> findById(Long id) {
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

}
