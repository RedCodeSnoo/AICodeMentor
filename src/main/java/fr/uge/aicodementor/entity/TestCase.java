package fr.uge.aicodementor.entity;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "test_cases")
public class TestCase {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @SuppressWarnings("unused") // Justification: Champ géré par JPA
  private Long id;

  @Column(name = "junit_code", columnDefinition = "CLOB", nullable = false)
  private String junitCode;

  @Column(name = "order_index", nullable = false)
  private int orderIndex;

  private boolean visible;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  // FIX SPOTBUGS: On garde la protection sur le champ
  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA")
  private Exercise exercise;

  // Justification: Hibernate injecte sa propre implémentation de List, ce champ ne doit pas être final
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "testCase", cascade = CascadeType.REMOVE, orphanRemoval = true)
  private List<AnswerResult> answerResults = new ArrayList<>();

  public TestCase() {
  }

  public TestCase(String junitCode, int orderIndex, boolean visible, Exercise exercise) {
    this.junitCode = Objects.requireNonNull(junitCode);
    this.orderIndex = orderIndex;
    this.visible = visible;
    this.exercise = Objects.requireNonNull(exercise);
  }

  public Long getId() {
    return id;
  }

  public String getJunitCode() {
    return junitCode;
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

  public void internalAddAnswerResult(AnswerResult result) {
    Objects.requireNonNull(result);
    this.answerResults.add(result);
  }

  public List<AnswerResult> getAnswerResults() {
    return Collections.unmodifiableList(answerResults);
  }
}