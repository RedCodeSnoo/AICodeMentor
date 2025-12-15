package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.User;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
public class UserRepository {

  @PersistenceContext(unitName = "aicodementorPU")
  @SuppressWarnings("unused") // Justification: Champ injecté automatiquement par le conteneur (CDI/JPA)
  private EntityManager entityManager;

  public Optional<User> findById(Long id) {
    Objects.requireNonNull(id);
    var user = entityManager.find(User.class, id);
    return Optional.ofNullable(user);
  }

  @Transactional
  public User save(User user) {
    Objects.requireNonNull(user);
    if (user.getId() == null) {
      entityManager.persist(user);
      return user;
    } else {
      return entityManager.merge(user);
    }
  }

  public List<User> findAll() {
    return entityManager.createQuery("SELECT u FROM User u", User.class)
      .getResultList();
  }

  @Transactional
  public void deleteById(Long id) {
    Objects.requireNonNull(id);
    findById(id).ifPresent(entityManager::remove);
  }
}