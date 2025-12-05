package fr.uge.aicodementor.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "concepts")
public final class Concept {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(nullable = false, length = 100)
  private final String name;

  @JsonIgnore
  @ManyToMany(mappedBy = "concepts")
  private final List<Exercise> exercises = new ArrayList<>();

  public Concept() {
    this.id = null;
    this.name = null;
    super();
  }

  public Concept(String name) {
    this.id = null;
    this.name = Objects.requireNonNull(name);
    super();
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

  public void internalAddExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    if (!this.exercises.contains(exercise)) {
      this.exercises.add(exercise);
    }
  }
}