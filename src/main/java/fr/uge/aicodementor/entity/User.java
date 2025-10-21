package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "users")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 150)
  private String email;

  @Column(name = "first_name", nullable = false, length = 100)
  private String firstName;

  @Column(name = "last_name", nullable = false, length = 100)
  private String lastName;

  @Column(nullable = false, length = 255)
  private String password;

  @Column(nullable = false, length = 20)
  private String role;

  @Column(name = "created_at")
  private LocalDateTime createdAt = LocalDateTime.now();

  @OneToMany(mappedBy = "createdBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Exercise> createdExercises = new ArrayList<Exercise>();

  @OneToMany(mappedBy = "answeredBy", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Answer> answers = new ArrayList<Answer>();

  public User() {
  }

  public User(String email, String firstName, String lastName, String password, String role) {
    this.email = Objects.requireNonNull(email);
    this.firstName = Objects.requireNonNull(firstName);
    this.lastName = Objects.requireNonNull(lastName);
    this.password = Objects.requireNonNull(password);
    this.role = Objects.requireNonNull(role);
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

  public String getPassword() {
    return password;
  }

  public String getRole() {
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
    Objects.requireNonNull(email);
    this.email = email;
  }

  public void setFirstName(String firstName) {
    Objects.requireNonNull(firstName);
    this.firstName = firstName;
  }

  public void setLastName(String lastName) {
    Objects.requireNonNull(lastName);
    this.lastName = lastName;
  }

  public void setPassword(String password) {
    Objects.requireNonNull(password);
    this.password = password;
  }

  public void setRole(String role) {
    Objects.requireNonNull(role);
    this.role = role;
  }

  public void addExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    createdExercises.add(exercise);
  }

  public void addAnswer(Answer answer) {
    Objects.requireNonNull(answer);
    answers.add(answer);
  }
}
