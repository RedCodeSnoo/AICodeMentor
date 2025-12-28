package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.User;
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
public class UserRepository {
  private static final Logger logger = LoggerFactory.getLogger(UserRepository.class);

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  public Optional<User> findById(Long id) {
    Objects.requireNonNull(id);
    logger.trace("Recherche utilisateur par ID: {}", id);
    var user = entityManager.find(User.class, id);
    return Optional.ofNullable(user);
  }

  @Transactional
  public User save(User user) {
    Objects.requireNonNull(user);
    if (user.getId() == null) {
      logger.debug("Persistance d'un nouvel utilisateur : {}", user.getEmail());
      entityManager.persist(user);
      return user;
    }
    logger.debug("Mise a jour de l'utilisateur ID: {}", user.getId());
    return entityManager.merge(user);
  }

  public Optional<User> findByEmail(String email) {
    Objects.requireNonNull(email);
    return entityManager.createQuery("SELECT u FROM User u WHERE u.email = :email", User.class)
            .setParameter("email", email)
            .getResultStream()
            .findFirst();
  }

  public List<User> findAll() {
    logger.trace("Requete findAll sur les utilisateurs");
    return entityManager.createQuery("SELECT u FROM User u", User.class).getResultList();
  }

  @Transactional
  public void deleteById(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(entityManager::remove);
    logger.debug("Suppression definitive de l'utilisateur ID: {}", id);
  }
}