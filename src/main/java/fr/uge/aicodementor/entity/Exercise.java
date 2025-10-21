package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "exercises")
public class Exercise {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 255)
  private String title;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(length = 20)
  private String difficulty;

  @Column(length = 50)
  private String language;

  @Column(name = "function_signature", length = 255)
  private String functionSignature;

  @Column(name = "solution_code", columnDefinition = "TEXT")
  private String solutionCode;

  @Column(name = "created_at")
  private LocalDateTime createdAt = LocalDateTime.now();

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  private boolean published;

  @ManyToOne
  @JoinColumn(name = "created_by", nullable = false)
  private User createdBy;

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<TestCase> testCases = new ArrayList<>();

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Answer> answers = new ArrayList<>();

  @ManyToMany
  @JoinTable(
    name = "exercise_concepts",
    joinColumns = @JoinColumn(name = "exercise_id"),
    inverseJoinColumns = @JoinColumn(name = "concept_id")
  )
  private List<Concept> concepts = new ArrayList<>();

  public Exercise() {
  }

  public Exercise(String title, String description, String difficulty, String language, String functionSignature, String solutionCode, User createdBy) {
    this.title = Objects.requireNonNull(title);
    this.description = Objects.requireNonNull(description);
    this.difficulty = Objects.requireNonNull(difficulty);
    this.language = Objects.requireNonNull(language);
    this.functionSignature = Objects.requireNonNull(functionSignature);
    this.solutionCode = Objects.requireNonNull(solutionCode);
    this.createdBy = Objects.requireNonNull(createdBy);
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

  public String getDifficulty() {
    return difficulty;
  }

  public String getLanguage() {
    return language;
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

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public User getCreatedBy() {
    return createdBy;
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

  public void setTitle(String title) {
    Objects.requireNonNull(title);
    this.title = title;
  }

  public void setDescription(String description) {
    Objects.requireNonNull(description);
    this.description = description;
  }

  public void setDifficulty(String difficulty) {
    Objects.requireNonNull(difficulty);
    this.difficulty = difficulty;
  }

  public void setLanguage(String language) {
    Objects.requireNonNull(language);
    this.language = language;
  }

  public void setFunctionSignature(String functionSignature) {
    Objects.requireNonNull(functionSignature);
    this.functionSignature = functionSignature;
  }

  public void setSolutionCode(String solutionCode) {
    Objects.requireNonNull(solutionCode);
    this.solutionCode = solutionCode;
  }

  public void setPublished(boolean published) {
    this.published = published;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    Objects.requireNonNull(updatedAt);
    this.updatedAt = updatedAt;
  }

  public void setCreatedBy(User createdBy) {
    Objects.requireNonNull(createdBy);
    this.createdBy = createdBy;
  }

  public void addTestCase(TestCase testCase) {
    Objects.requireNonNull(testCase);
    testCases.add(testCase);
  }

  public void addAnswer(Answer answer) {
    Objects.requireNonNull(answer);
    answers.add(answer);
  }

  public void addConcept(Concept concept) {
    Objects.requireNonNull(concept);
    concepts.add(concept);
  }
}
