package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Concept;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class ConceptRepository {
  private static final Logger logger = LoggerFactory.getLogger(ConceptRepository.class);

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  public Optional<Concept> findByName(String name) {
    Objects.requireNonNull(name);
    logger.trace("Recherche du concept par nom : {}", name);
    try {
      return Optional.of(entityManager.createQuery("SELECT c FROM Concept c WHERE c.name = :name", Concept.class)
        .setParameter("name", name)
        .getSingleResult());
    } catch (NoResultException e) {
      return Optional.empty();
    }
  }

  @Transactional
  public Concept save(Concept concept) {
    Objects.requireNonNull(concept);
    if (concept.getId() == null) {
      logger.debug("Creation d'un nouveau concept : {}", concept.getName());
      entityManager.persist(concept);
      return concept;
    } else {
      logger.debug("Mise a jour du concept ID: {}", concept.getId());
      return entityManager.merge(concept);
    }
  }
}