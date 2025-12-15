package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Concept;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class ConceptRepository {

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  public Optional<Concept> findByName(String name) {
    Objects.requireNonNull(name);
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
      entityManager.persist(concept);
      return concept;
    } else {
      return entityManager.merge(concept);
    }
  }
}