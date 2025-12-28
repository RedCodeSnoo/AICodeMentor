package fr.uge.aicodementor.entity;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "answer_results")
public class AnswerResult {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  // Justification: Champ géré automatiquement par JPA/Hibernate, non utilisé directement dans le code Java
  @SuppressWarnings("unused")
  private Long id;

  private boolean passed;

  @Column(columnDefinition = "CLOB")
  private String message;

  @Column(columnDefinition = "CLOB")
  private String hint;

  @Column(name = "execution_time_ms")
  private int executionTimeMs;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "test_case_id", nullable = false)
  private TestCase testCase;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answer_id", nullable = false)
  private Answer answer;

  public AnswerResult() {
  }

  // Justification: Les entités JPA ne peuvent pas être 'final' (requis pour les proxies Hibernate).
  @SuppressFBWarnings(value = "CT_CONSTRUCTOR_THROW", justification = "JPA Entity cannot be final; Finalizers are deprecated")
  public AnswerResult(boolean passed, String message, String hint,
                      int executionTimeMs, TestCase testCase, Answer answer) {
    if (executionTimeMs < 0) {
      throw new IllegalArgumentException("executionTimeMs must be positive");
    }
    this.passed = passed;
    this.message = Objects.requireNonNull(message);
    this.hint = Objects.requireNonNull(hint);
    this.executionTimeMs = executionTimeMs;
    this.testCase = Objects.requireNonNull(testCase);
    this.answer = Objects.requireNonNull(answer);
    this.answer.internalAddResult(this);
    this.testCase.internalAddAnswerResult(this);
  }

  public Long getId() { return id; }
  public boolean isPassed() { return passed; }
  public String getMessage() { return message; }
  public String getHint() { return hint; }
  public int getExecutionTimeMs() { return executionTimeMs; }

  public TestCase getTestCase() { return testCase; }
  public Answer getAnswer() { return answer; }
}