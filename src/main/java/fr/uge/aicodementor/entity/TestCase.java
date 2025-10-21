package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "test_cases")
public class TestCase {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String input;

  @Column(name = "expected_output", columnDefinition = "TEXT", nullable = false)
  private String expectedOutput;

  @Column(name = "order_index", nullable = false)
  private int orderIndex;

  private boolean visibility;

  @ManyToOne
  @JoinColumn(name = "exercise_id", nullable = false)
  private Exercise exercise;

  public TestCase() {
  }

  public TestCase(String input, String expectedOutput, int orderIndex, boolean visibility, Exercise exercise) {
    this.input = Objects.requireNonNull(input);
    this.expectedOutput = Objects.requireNonNull(expectedOutput);
    this.orderIndex = orderIndex;
    this.visibility = visibility;
    this.exercise = Objects.requireNonNull(exercise);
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

  public boolean isVisibility() {
    return visibility;
  }

  public Exercise getExercise() {
    return exercise;
  }

  public void setInput(String input) {
    Objects.requireNonNull(input);
    this.input = input;
  }

  public void setExpectedOutput(String expectedOutput) {
    Objects.requireNonNull(expectedOutput);
    this.expectedOutput = expectedOutput;
  }

  public void setOrderIndex(int orderIndex) {
    this.orderIndex = orderIndex;
  }

  public void setVisibility(boolean visibility) {
    this.visibility = visibility;
  }

  public void setExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    this.exercise = exercise;
  }
}
