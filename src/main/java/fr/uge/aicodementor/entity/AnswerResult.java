package fr.uge.aicodementor.entity;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.json.bind.annotation.JsonbTransient;
import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "answer_results")
public final class AnswerResult {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  private final boolean passed;

  @Column(columnDefinition = "CLOB")
  private final String message;

  @Column(columnDefinition = "CLOB")
  private final String hint;

  @Column(name = "execution_time_ms")
  private final int executionTimeMs;

  @JsonbTransient
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "test_case_id", nullable = false)
  private final TestCase testCase;

  @JsonbTransient
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answer_id", nullable = false)
  private final Answer answer;

  public AnswerResult() {
    this.id = null;
    this.passed = false;
    this.message = null;
    this.hint = null;
    this.executionTimeMs = 0;
    this.testCase = null;
    this.answer = null;
  }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "Entité JPA : identité de l'objet requise")
  public AnswerResult(boolean passed, String message, String hint,
                      int executionTimeMs, TestCase testCase, Answer answer) {
    this.id = null;
    this.passed = passed;
    this.message = Objects.requireNonNull(message);
    this.hint = Objects.requireNonNull(hint);
    this.executionTimeMs = executionTimeMs;
    this.testCase = Objects.requireNonNull(testCase);
    this.answer = Objects.requireNonNull(answer);
    this.answer.internalAddResult(this);
  }

  public Long getId() { return id; }
  public boolean isPassed() { return passed; }
  public String getMessage() { return message; }
  public String getHint() { return hint; }
  public int getExecutionTimeMs() { return executionTimeMs; }
  public TestCase getTestCase() { return testCase; }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA : identité de l'objet requise")
  public Answer getAnswer() { return answer; }
}