package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Answer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

@ApplicationScoped
public class AnswerRepository {
  private static final Logger logger = LoggerFactory.getLogger(AnswerRepository.class);

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  @Transactional
  public Answer save(Answer answer) {
    Objects.requireNonNull(answer);
    if (answer.getId() == null) {
      logger.debug("Creation d'une nouvelle reponse pour user: {} sur exercice: {}",
              answer.getAnsweredBy().getId(), answer.getExercise().getId());
      entityManager.persist(answer);
      return answer;
    }
    logger.debug("Mise a jour de la reponse ID: {}", answer.getId());
    return entityManager.merge(answer);
  }

  @Transactional
  public void delete(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(entityManager::remove);
  }

  @Transactional
  public void saveHint(Long answerResultId, String hint) {
    Objects.requireNonNull(answerResultId);
    Objects.requireNonNull(hint);
    logger.debug("Mise a jour d'un indice pour AnswerResult ID: {}", answerResultId);
    entityManager.createQuery("UPDATE AnswerResult r SET r.hint = :hint WHERE r.id = :id")
            .setParameter("hint", hint)
            .setParameter("id", answerResultId)
            .executeUpdate();
  }

  public Optional<Answer> findById(Long id) {
    Objects.requireNonNull(id);
    var answer = entityManager.find(Answer.class, id);
    return Optional.ofNullable(answer);
  }

  public List<Answer> findAll() {
    return entityManager.createQuery("SELECT e FROM Answer e", Answer.class).getResultList();
  }

  public Optional<Answer> findLatestByExerciseAndUser(Long exerciseId, Long userId) {
    Objects.requireNonNull(exerciseId);
    Objects.requireNonNull(userId);
    logger.trace("Recherche de la derniere reponse (exercice: {}, user: {})", exerciseId, userId);
    try {
      var query = entityManager.createQuery("""
              SELECT a FROM Answer a
              LEFT JOIN FETCH a.results
              WHERE a.exercise.id = :exId AND a.answeredBy.id = :userId
              ORDER BY a.answeredAt DESC, a.id DESC
              """, Answer.class);

      return Optional.of(query.setParameter("exId", exerciseId)
              .setParameter("userId", userId)
              .setMaxResults(1)
              .getSingleResult());
    } catch (NoResultException e) {
      return Optional.empty();
    }
  }

  public long countByUserId(Long userId) {
    Objects.requireNonNull(userId);
    logger.trace("Comptage des reponses pour user: {}", userId);
    return entityManager.createQuery("SELECT COUNT(a) FROM Answer a WHERE a.answeredBy.id = :userId", Long.class)
            .setParameter("userId", userId)
            .getSingleResult();
  }

  public long countDistinctExercisesSolvedByUser(Long userId) {
    Objects.requireNonNull(userId);
    return entityManager.createQuery("""
                    SELECT COUNT(DISTINCT a.exercise.id) FROM Answer a
                    JOIN a.exercise e
                    WHERE a.answeredBy.id = :userId
                    AND a.status = 'SUCCESS'
                    AND e.published = true
                    """, Long.class)
            .setParameter("userId", userId)
            .getSingleResult();
  }

  public Map<String, Long> countSolvedByDifficulty(Long userId) {
    return countGroupedAttribute(userId, "difficulty");
  }

  public Map<String, Long> countSolvedByLanguage(Long userId) {
    return countGroupedAttribute(userId, "language");
  }

  private Map<String, Long> countGroupedAttribute(Long userId, String attribute) {
    Objects.requireNonNull(userId);
    var jpql = """
            SELECT a.exercise.%1$s, COUNT(DISTINCT a.exercise.id)%n\
            FROM Answer a%n\
            WHERE a.answeredBy.id = :userId AND a.status = 'SUCCESS'%n\
            GROUP BY a.exercise.%1$s\
            """.formatted(attribute);

    var results = entityManager.createQuery(jpql, Object[].class)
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
    logger.trace("Calcul du total des tentatives pour user: {}", userId);
    var jpql = """
            SELECT COUNT(a) FROM Answer a
            WHERE a.answeredBy.id = :userId
            AND a.exercise.id IN (
                SELECT DISTINCT b.exercise.id FROM Answer b
                WHERE b.answeredBy.id = :userId AND b.status = 'SUCCESS'
            )
            """;
    return entityManager.createQuery(jpql, Long.class)
            .setParameter("userId", userId)
            .getSingleResult();
  }

  public List<java.sql.Date> findActivityDates(Long userId) {
    Objects.requireNonNull(userId);
    logger.trace("Recuperation des dates d'activite pour user: {}", userId);
    return entityManager.createQuery("""
                    SELECT DISTINCT CAST(a.answeredAt AS date)
                    FROM Answer a
                    WHERE a.answeredBy.id = :userId
                    ORDER BY CAST(a.answeredAt AS date) DESC
                    """, java.sql.Date.class)
            .setParameter("userId", userId)
            .getResultList();
  }

  public long countHintsUsedByUser(Long userId) {
    Objects.requireNonNull(userId);
    logger.trace("Comptage des indices utilises par user: {}", userId);
    var jpql = """
            SELECT COUNT(r) FROM AnswerResult r
            JOIN r.answer a
            WHERE a.answeredBy.id = :userId
            AND r.hint IS NOT NULL
            AND r.hint <> 'Pas d''indice.'
            AND r.hint <> ''
            """;
    return entityManager.createQuery(jpql, Long.class)
            .setParameter("userId", userId)
            .getSingleResult();
  }

  public List<Long> findSolvedExerciseIdsByUser(Long userId) {
    Objects.requireNonNull(userId);
    logger.trace("Recuperation des IDs d'exercices resolus pour user: {}", userId);
    return entityManager.createQuery("""
                    SELECT DISTINCT a.exercise.id FROM Answer a
                    WHERE a.answeredBy.id = :uid AND a.status = 'SUCCESS'
                    """, Long.class)
            .setParameter("uid", userId)
            .getResultList();
  }
}