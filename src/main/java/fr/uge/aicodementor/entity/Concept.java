package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "concepts")
public class Concept {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 100)
  private String name;

  @ManyToMany(mappedBy = "concepts")
  private List<Exercise> exercises = new ArrayList<>();

  public Concept() {
  }

  public Concept(String name) {
    Objects.requireNonNull(name);
    this.name = name;
  }

  public Long getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public List<Exercise> getExercises() {
    return new ArrayList<>(exercises);
  }

  public void setName(String name) {
    Objects.requireNonNull(name);
    this.name = name;
  }

  public void addExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    exercises.add(exercise);
  }
}
