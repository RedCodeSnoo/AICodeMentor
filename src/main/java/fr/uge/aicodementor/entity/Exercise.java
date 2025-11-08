package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "exercises")
public final class Exercise {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(nullable = false, length = 255)
  private String title;

  @Column(columnDefinition = "CLOB")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private Difficulty difficulty;

  @Enumerated(EnumType.STRING)
  @Column(length = 50)
  private final Language language;

  @Column(name = "function_signature", length = 255)
  private String functionSignature;

  @Column(name = "solution_code", columnDefinition = "CLOB")
  private String solutionCode;

  @Column(name = "created_at")
  private final LocalDateTime createdAt;

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  private boolean published;

  @ManyToOne(fetch = FetchType.EAGER)
  @JoinColumn(name = "created_by", nullable = false)
  private final User createdBy;

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<TestCase> testCases = new ArrayList<>();

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<Answer> answers = new ArrayList<>();

  @ManyToMany
  @JoinTable(
    name = "exercise_concepts",
    joinColumns = @JoinColumn(name = "exercise_id"),
    inverseJoinColumns = @JoinColumn(name = "concept_id")
  )
  private final List<Concept> concepts = new ArrayList<>();

  public Exercise() { // for JPA
    this.id = null;
    this.createdAt = LocalDateTime.now();
    this.createdBy = null;
    this.language = null;
  }

  public Exercise(String title, String description, Difficulty difficulty, Language language,
                  String functionSignature, String solutionCode, User createdBy) {
    this.id = null;
    this.title = Objects.requireNonNull(title);
    this.description = Objects.requireNonNull(description);
    this.difficulty = Objects.requireNonNull(difficulty);
    this.language = Objects.requireNonNull(language);
    this.functionSignature = Objects.requireNonNull(functionSignature);
    this.solutionCode = Objects.requireNonNull(solutionCode);
    this.createdBy = Objects.requireNonNull(createdBy);
    this.createdAt = LocalDateTime.now();
    this.published = false;
  }

  @PreUpdate
  private void onUpdate() {
    this.updatedAt = LocalDateTime.now();
  }

  public TestCase addTestCase(String input, String expectedOutput, int orderIndex, boolean visibility) {
    TestCase testCase = new TestCase(input, expectedOutput, orderIndex, visibility, this);
    this.testCases.add(testCase);
    return testCase;
  }

  public Answer addAnswer(String code, String status, String feedback, User user) {
    Answer answer = new Answer(code, status, feedback, user, this);
    this.answers.add(answer);
    return answer;
  }

  public void removeTestCase(TestCase testCase) {
    this.testCases.remove(testCase);
  }

  public void removeAnswer(Answer answer) {
    this.answers.remove(answer);
  }

  public List<TestCase> getTestCases() {
    return Collections.unmodifiableList(testCases);
  }

  public List<Answer> getAnswers() {
    return Collections.unmodifiableList(answers);
  }

  public Long getId() {
    return id;
  }

}