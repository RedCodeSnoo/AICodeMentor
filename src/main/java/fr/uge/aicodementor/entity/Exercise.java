package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(length = 20)
  private String difficulty;

  @Column(length = 50)
  private final String language;

  @Column(name = "function_signature", length = 255)
  private String functionSignature;

  @Column(name = "solution_code", columnDefinition = "TEXT")
  private String solutionCode;

  @Column(name = "created_at")
  private final LocalDateTime createdAt;

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  private boolean published;

  @ManyToOne(fetch = FetchType.LAZY)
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

  protected Exercise() {
    this.id = null;
    this.createdAt = LocalDateTime.now();
    this.createdBy = null;
    this.language = null;
  }

  public Exercise(String title, String description, String difficulty, String language,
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
    this.createdBy.internalAddExercise(this);
  }

  public Long getId() {
    return id;
  }
  public String getLanguage() {
    return language;
  }
  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
  public User getCreatedBy() {
    return createdBy;
  }
  public String getTitle() {
    return title;
  }
  public String getDescription() {
    return description;
  }
  public String getDifficulty() {
    return difficulty;
  }
  public String getFunctionSignature() {
    return functionSignature;
  }
  public String getSolutionCode() {
    return solutionCode;
  }
  public boolean isPublished() {
    return published;
  }
  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public List<TestCase> getTestCases() {
    return new ArrayList<>(testCases);
  }
  public List<Answer> getAnswers() {
    return new ArrayList<>(answers);
  }
  public List<Concept> getConcepts() {
    return new ArrayList<>(concepts);
  }

  private void touchUpdatedAt() {
    this.updatedAt = LocalDateTime.now();
  }
  public void setTitle(String title) {
    this.title = Objects.requireNonNull(title);
    touchUpdatedAt();
  }
  public void setDescription(String description) {
    this.description = Objects.requireNonNull(description);
    touchUpdatedAt();
  }
  public void setDifficulty(String difficulty) {
    this.difficulty = Objects.requireNonNull(difficulty);
    touchUpdatedAt();
  }
  public void setFunctionSignature(String functionSignature) {
    this.functionSignature = Objects.requireNonNull(functionSignature);
    touchUpdatedAt();
  }
  public void setSolutionCode(String solutionCode) {
    this.solutionCode = Objects.requireNonNull(solutionCode);
    touchUpdatedAt();
  }
  public void setPublished(boolean published) {
    this.published = published;
    touchUpdatedAt();
  }

  protected void internalAddTestCase(TestCase testCase) {
    Objects.requireNonNull(testCase);
    this.testCases.add(testCase);
  }

  protected void internalAddAnswer(Answer answer) {
    Objects.requireNonNull(answer);
    this.answers.add(answer);
  }

  public void addConcept(Concept concept) {
    Objects.requireNonNull(concept);
    if (!this.concepts.contains(concept)) {
      this.concepts.add(concept);
      concept.internalAddExercise(this);
    }
  }
}