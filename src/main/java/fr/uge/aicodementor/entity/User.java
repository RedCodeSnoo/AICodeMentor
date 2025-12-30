package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Role;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @SuppressWarnings("unused") // Justification: Champ géré par JPA/Hibernate
  private Long id;

  @Column(nullable = false, unique = true, length = 150)
  private String email;

  @Column(name = "first_name", nullable = false, length = 100)
  private String firstName;

  @Column(name = "last_name", nullable = false, length = 100)
  private String lastName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Role role;

  // Justification: Hibernate doit pouvoir modifier ce champ via réflexion (Hydratation)
  @SuppressWarnings("FieldMayBeFinal")
  @Column(name = "created_at")
  private LocalDateTime createdAt;

  // Justification: Hibernate injecte sa propre implémentation de List (PersistentBag)
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "createdBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Exercise> createdExercises = new ArrayList<>();

  // Justification: Hibernate injecte sa propre implémentation de List (PersistentBag)
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "answeredBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Answer> answers = new ArrayList<>();

  public User() {
    this.createdAt = LocalDateTime.now();
  }

  public User(String email, String firstName, String lastName, Role role) {
    this.email = Objects.requireNonNull(email);
    this.firstName = Objects.requireNonNull(firstName);
    this.lastName = Objects.requireNonNull(lastName);
    this.role = Objects.requireNonNull(role);
    this.createdAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getFirstName() {
    return firstName;
  }

  public String getLastName() {
    return lastName;
  }

  public Role getRole() {
    return role;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public List<Exercise> getCreatedExercises() {
    return Collections.unmodifiableList(createdExercises);
  }

  public List<Answer> getAnswers() {
    return Collections.unmodifiableList(answers);
  }
}