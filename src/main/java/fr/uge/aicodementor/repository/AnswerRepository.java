package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Language;

import java.util.*;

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

  @Transactional
  public void saveHint(Long answerResultId, String hint) {
    em.createQuery("UPDATE AnswerResult r SET r.hint = :hint WHERE r.id = :id")
      .setParameter("hint", hint)
      .setParameter("id", answerResultId)
      .executeUpdate();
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
      // AJOUT DE "LEFT JOIN FETCH a.results"
      return Optional.of(em.createQuery(
          "SELECT a FROM Answer a LEFT JOIN FETCH a.results WHERE a.exercise.id = :exId AND a.answeredBy.id = :userId ORDER BY a.answeredAt DESC", Answer.class)
        .setParameter("exId", exerciseId)
        .setParameter("userId", userId)
        .setMaxResults(1)
        .getSingleResult());
    } catch (NoResultException e) {
      return Optional.empty();
    }
  }

  public long countByUserId(Long userId) {
    Objects.requireNonNull(userId);
    return em.createQuery("SELECT COUNT(a) FROM Answer a WHERE a.answeredBy.id = :userId", Long.class)
      .setParameter("userId", userId)
      .getSingleResult();
  }

  public long countDistinctExercisesSolvedByUser(Long userId) {
    Objects.requireNonNull(userId);

    var jpql = "SELECT COUNT(DISTINCT a.exercise.id) FROM Answer a " +
      "JOIN a.exercise e " +
      "WHERE a.answeredBy.id = :userId " +
      "AND a.status = 'SUCCESS' " +
      "AND e.published = true";

    return em.createQuery(jpql, Long.class)
      .setParameter("userId", userId)
      .getSingleResult();
  }

  public Map<String, Long> countSolvedByDifficulty(Long userId) {
    Objects.requireNonNull(userId);
    var results = em.createQuery(
        "SELECT a.exercise.difficulty, COUNT(DISTINCT a.exercise.id) " +
          "FROM Answer a WHERE a.answeredBy.id = :userId AND a.status = 'SUCCESS' " +
          "GROUP BY a.exercise.difficulty", Object[].class)
      .setParameter("userId", userId)
      .getResultList();

    var map = new HashMap<String, Long>();
    for (var row : results) {
      // row[0] est l'enum Difficulty, row[1] est le count
      map.put(row[0].toString(), (Long) row[1]);
    }
    return map;
  }

  public Map<String, Long> countSolvedByLanguage(Long userId) {
    Objects.requireNonNull(userId);
    var results = em.createQuery(
        "SELECT a.exercise.language, COUNT(DISTINCT a.exercise.id) " +
          "FROM Answer a WHERE a.answeredBy.id = :userId AND a.status = 'SUCCESS' " +
          "GROUP BY a.exercise.language", Object[].class)
      .setParameter("userId", userId)
      .getResultList();

    var map = new HashMap<String, Long>();
    for (var row : results) {
      map.put(row[0].toString(), (Long) row[1]);
    }
    return map;
  }

  public long countTotalAttemptsForSolvedExercises(Long userId) {
    Objects.requireNonNull(userId);
    var jpql = "SELECT COUNT(a) FROM Answer a " +
      "WHERE a.answeredBy.id = :userId " +
      "AND a.exercise.id IN (" +
      "    SELECT DISTINCT b.exercise.id FROM Answer b " +
      "    WHERE b.answeredBy.id = :userId AND b.status = 'SUCCESS'" +
      ")";
    return em.createQuery(jpql, Long.class)
      .setParameter("userId", userId)
      .getSingleResult();
  }

  public List<java.sql.Date> findActivityDates(Long userId) {
    Objects.requireNonNull(userId);
    // On récupère juste les dates distinctes (sans l'heure)
    return em.createQuery(
        "SELECT DISTINCT CAST(a.answeredAt AS date) FROM Answer a WHERE a.answeredBy.id = :userId ORDER BY CAST(a.answeredAt AS date) DESC",
        java.sql.Date.class)
      .setParameter("userId", userId)
      .getResultList();
  }

  public long countHintsUsedByUser(Long userId) {
    Objects.requireNonNull(userId);
    var jpql = "SELECT COUNT(r) FROM AnswerResult r " +
      "JOIN r.answer a " +
      "WHERE a.answeredBy.id = :userId " +
      "AND r.hint IS NOT NULL " +
      "AND r.hint <> 'Pas d''indice.' " +
      "AND r.hint <> ''";

    return em.createQuery(jpql, Long.class)
      .setParameter("userId", userId)
      .getSingleResult();
  }

  public List<Long> findSolvedExerciseIdsByUser(Long userId) {
    Objects.requireNonNull(userId);
    return em.createQuery(
        "SELECT DISTINCT a.exercise.id FROM Answer a " +
          "WHERE a.answeredBy.id = :uid AND a.status = 'SUCCESS'", Long.class)
      .setParameter("uid", userId)
      .getResultList();
  }

}