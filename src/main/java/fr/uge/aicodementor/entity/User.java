package fr.uge.aicodementor.entity;

import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "users")
public final class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(nullable = false, unique = true, length = 150)
  private String email;

  @Column(name = "first_name", nullable = false, length = 100)
  private String firstName;

  @Column(name = "last_name", nullable = false, length = 100)
  private String lastName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Role role;

  @Column(name = "created_at")
  private final LocalDateTime createdAt;

  @JsonbTransient // Correct (JSON-B) - Empêche LazyInitializationException
  @OneToMany(mappedBy = "createdBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<Exercise> createdExercises = new ArrayList<>();

  @JsonbTransient // Correct (JSON-B) - Empêche LazyInitializationException
  @OneToMany(mappedBy = "answeredBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<Answer> answers = new ArrayList<>();

  public User() {
    this.id = null;
    this.createdAt = LocalDateTime.now();
  }

  public User(String email, String firstName, String lastName, Role role) {
    this.id = null;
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
    return new ArrayList<>(createdExercises);
  }

  public List<Answer> getAnswers() {
    return new ArrayList<>(answers);
  }

  public void setEmail(String email) {
    this.email = Objects.requireNonNull(email);
  }

  public void setFirstName(String firstName) {
    this.firstName = Objects.requireNonNull(firstName);
  }

  public void setLastName(String lastName) {
    this.lastName = Objects.requireNonNull(lastName);
  }

  public void setRole(Role role) {
    this.role = Objects.requireNonNull(role);
  }

  public void internalAddExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    this.createdExercises.add(exercise);
  }

  public void internalAddAnswer(Answer answer) {
    Objects.requireNonNull(answer);
    this.answers.add(answer);
  }
}