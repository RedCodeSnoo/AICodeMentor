package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "answer_results")
public class AnswerResult {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private boolean passed;

  @Column(columnDefinition = "TEXT")
  private String message;

  @Column(columnDefinition = "TEXT")
  private String hint;

  @Column(name = "execution_time_ms")
  private int executionTimeMs;

  @ManyToOne
  @JoinColumn(name = "test_case_id", nullable = false)
  private TestCase testCase;

  @ManyToOne
  @JoinColumn(name = "answer_id", nullable = false)
  private Answer answer;

  public AnswerResult() {
  }

  public AnswerResult(boolean passed, String message, String hint, int executionTimeMs, TestCase testCase, Answer answer) {
    this.passed = passed;
    this.message = Objects.requireNonNull(message);
    this.hint = Objects.requireNonNull(hint);
    this.executionTimeMs = executionTimeMs;
    this.testCase = Objects.requireNonNull(testCase);
    this.answer = Objects.requireNonNull(answer);
  }

  public Long getId() {
    return id;
  }

  public boolean isPassed() {
    return passed;
  }

  public String getMessage() {
    return message;
  }

  public String getHint() {
    return hint;
  }

  public int getExecutionTimeMs() {
    return executionTimeMs;
  }

  public TestCase getTestCase() {
    return testCase;
  }

  public Answer getAnswer() {
    return answer;
  }

  public void setPassed(boolean passed) {
    this.passed = passed;
  }

  public void setMessage(String message) {
    Objects.requireNonNull(message);
    this.message = message;
  }

  public void setHint(String hint) {
    Objects.requireNonNull(hint);
    this.hint = hint;
  }

  public void setExecutionTimeMs(int executionTimeMs) {
    this.executionTimeMs = executionTimeMs;
  }

  public void setTestCase(TestCase testCase) {
    Objects.requireNonNull(testCase);
    this.testCase = testCase;
  }

  public void setAnswer(Answer answer) {
    Objects.requireNonNull(answer);
    this.answer = answer;
  }
}
