package fr.uge.aicodementor.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "test_cases")
public final class TestCase {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(name = "junit_code", columnDefinition = "CLOB", nullable = false)
  private String junitCode;

  @Column(name = "order_index", nullable = false)
  private final int orderIndex;

  private boolean visible;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  private Exercise exercise;

  @JsonIgnore
  @OneToMany(mappedBy = "testCase", cascade = CascadeType.REMOVE, orphanRemoval = true)
  private final List<AnswerResult> answerResults = new ArrayList<>();

  public TestCase() {
    this.id = null;
    this.junitCode = null;
    this.orderIndex = 0;
    this.visible = false;
    this.exercise = null;
    super();
  }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "Entité JPA")
  public TestCase(String junitCode, int orderIndex, boolean visible, Exercise exercise) {
    this.id = null;
    this.junitCode = Objects.requireNonNull(junitCode);
    this.orderIndex = orderIndex;
    this.visible = visible;
    this.exercise = Objects.requireNonNull(exercise);
    super();
  }

  public void setJunitCode(String junitCode) {
    Objects.requireNonNull(junitCode);
    this.junitCode = junitCode;
  }
  public void setVisible(boolean visible) {
    this.visible = visible;
  }

  public Long getId() { return id; }
  public String getJunitCode() { return junitCode; }
  public int getOrderIndex() { return orderIndex; }
  public boolean isVisible() { return visible; }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA")
  public Exercise getExercise() { return exercise; }

  public List<AnswerResult> getAnswerResults() {
    return new ArrayList<>(answerResults);
  }
}