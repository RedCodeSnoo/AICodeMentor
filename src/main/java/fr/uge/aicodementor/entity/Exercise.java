package fr.uge.aicodementor.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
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
  private Language language;

  @Column(columnDefinition = "CLOB")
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

  @JsonIgnore
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<TestCase> testCases = new ArrayList<>();

  @JsonIgnore
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<Answer> answers = new ArrayList<>();

  @ManyToMany(fetch = FetchType.EAGER)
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
    super();
  }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "Entité JPA")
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
    super();
  }

  public void updateContent(String title, String description, Difficulty difficulty,
                            Language language, String functionSignature, String solutionCode) {
    this.title = Objects.requireNonNull(title);
    this.description = Objects.requireNonNull(description);
    this.difficulty = Objects.requireNonNull(difficulty);
    this.language = Objects.requireNonNull(language);
    this.functionSignature = Objects.requireNonNull(functionSignature);
    this.solutionCode = Objects.requireNonNull(solutionCode);
  }

  public void clearTestCases() {
    this.testCases.clear();
  }

  public Long getId() { return id; }
  public String getTitle() { return title; }
  public String getDescription() { return description; }
  public Difficulty getDifficulty() { return difficulty; }
  public Language getLanguage() { return language; }
  public String getFunctionSignature() { return functionSignature; }
  public String getSolutionCode() { return solutionCode; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
  public boolean isPublished() { return published; }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA")
  public User getCreatedBy() { return createdBy; }

  public List<TestCase> getTestCases() { return Collections.unmodifiableList(testCases); }
  public List<Answer> getAnswers() { return Collections.unmodifiableList(answers); }
  public List<Concept> getConcepts() { return Collections.unmodifiableList(concepts); }

  @PreUpdate
  private void onUpdate() {
    this.updatedAt = LocalDateTime.now();
  }

  public void addConcept(Concept concept) {
    Objects.requireNonNull(concept);
    if (!this.concepts.contains(concept)) {
      this.concepts.add(concept);
    }
  }

  public void clearConcepts() {
    this.concepts.clear();
  }

  public void setPublished(boolean published) {
    this.published = published;
  }
}