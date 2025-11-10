package fr.uge.aicodementor.entity;

import jakarta.json.bind.annotation.JsonbTransient;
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

  @JsonbTransient
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<TestCase> testCases = new ArrayList<>();

  @JsonbTransient
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<Answer> answers = new ArrayList<>();

  @JsonbTransient
  @ManyToMany
  @JoinTable(
    name = "exercise_concepts",
    joinColumns = @JoinColumn(name = "exercise_id"),
    inverseJoinColumns = @JoinColumn(name = "concept_id")
  )
  private final List<Concept> concepts = new ArrayList<>();

  public Exercise() {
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
//    this.createdBy.internalAddExercise(this);
  }

  public Long getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public Difficulty getDifficulty() {
    return difficulty;
  }

  public Language getLanguage() {
    return language;
  }

  public String getFunctionSignature() {
    return functionSignature;
  }

  public String getSolutionCode() {
    return solutionCode;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public boolean isPublished() {
    return published;
  }

  public User getCreatedBy() {
    return createdBy;
  }

  public List<TestCase> getTestCases() {
    return Collections.unmodifiableList(testCases);
  }

  public List<Answer> getAnswers() {
    return Collections.unmodifiableList(answers);
  }

  public List<Concept> getConcepts() {
    return Collections.unmodifiableList(concepts);
  }

  @PreUpdate
  private void onUpdate() {
    this.updatedAt = LocalDateTime.now();
  }

  public void setTitle(String title) {
    this.title = Objects.requireNonNull(title);
  }

  public void setDescription(String description) {
    this.description = Objects.requireNonNull(description);
  }

  public void setDifficulty(Difficulty difficulty) {
    this.difficulty = Objects.requireNonNull(difficulty);
  }

  public void setFunctionSignature(String functionSignature) {
    this.functionSignature = Objects.requireNonNull(functionSignature);
  }

  public void setSolutionCode(String solutionCode) {
    this.solutionCode = Objects.requireNonNull(solutionCode);
  }

  public void setPublished(boolean published) {
    this.published = published;
  }

  public void internalAddTestCase(TestCase testCase) {
    Objects.requireNonNull(testCase);
    this.testCases.add(testCase);
  }

  public void internalAddAnswer(Answer answer) {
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