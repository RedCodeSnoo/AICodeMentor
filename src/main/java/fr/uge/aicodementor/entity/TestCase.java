package fr.uge.aicodementor.entity;

import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "test_cases")
public final class TestCase {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(columnDefinition = "CLOB", nullable = false)
  private final String input;

  @Column(name = "expected_output", columnDefinition = "CLOB", nullable = false)
  private final String expectedOutput;

  @Column(name = "order_index", nullable = false)
  private final int orderIndex;

  private final boolean visible;

  @JsonbTransient
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  private final Exercise exercise;

  public TestCase() {
    this.id = null;
    this.input = null;
    this.expectedOutput = null;
    this.orderIndex = 0;
    this.visible = false;
    this.exercise = null;
  }

  public TestCase(String input, String expectedOutput, int orderIndex,
                  boolean visible, Exercise exercise) {
    this.id = null;
    this.input = Objects.requireNonNull(input);
    this.expectedOutput = Objects.requireNonNull(expectedOutput);
    this.orderIndex = orderIndex;
    this.visible = visible;
    this.exercise = Objects.requireNonNull(exercise);
    this.exercise.internalAddTestCase(this);
  }

  public Long getId() {
    return id;
  }

  public String getInput() {
    return input;
  }

  public String getExpectedOutput() {
    return expectedOutput;
  }

  public int getOrderIndex() {
    return orderIndex;
  }

  public boolean isVisible() {
    return visible;
  }

  public Exercise getExercise() {
    return exercise;
  }
}