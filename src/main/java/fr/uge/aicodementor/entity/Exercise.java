package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "exercises")
public class Exercise {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @SuppressWarnings("unused") // Justification: Champ géré automatiquement par JPA/Hibernate
  private Long id;

  @Column(nullable = false)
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

  // Justification: Hibernate doit pouvoir hydrater ce champ via réflexion
  @SuppressWarnings("FieldMayBeFinal")
  @Column(name = "created_at")
  private LocalDateTime createdAt;

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  private boolean published;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by", nullable = false)
  private User createdBy;

  // Justification: Hibernate injecte sa propre implémentation de List
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<TestCase> testCases = new ArrayList<>();

  // Justification: Hibernate injecte sa propre implémentation de List
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Answer> answers = new ArrayList<>();

  // Justification: Hibernate injecte sa propre implémentation de List.
  @SuppressWarnings("FieldMayBeFinal")
  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
          name = "exercise_concepts",
          joinColumns = @JoinColumn(name = "exercise_id"),
          inverseJoinColumns = @JoinColumn(name = "concept_id")
  )
  private List<Concept> concepts = new ArrayList<>();

  public Exercise() {
    this.createdAt = LocalDateTime.now();
  }

  public Exercise(String title, String description, Difficulty difficulty, Language language,
                  String functionSignature, String solutionCode, User createdBy) {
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

  public void clearConcepts() {
    this.concepts.clear();
  }

  public void addConcept(Concept concept) {
    Objects.requireNonNull(concept);
    if (!this.concepts.contains(concept)) {
      this.concepts.add(concept);
    }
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

  public void setPublished(boolean published) {
    this.published = published;
  }

  public List<TestCase> getTestCases() {
    return Collections.unmodifiableList(testCases);
  }

  public List<Concept> getConcepts() {
    return Collections.unmodifiableList(concepts);
  }

  public List<Answer> getAnswers() {
    return Collections.unmodifiableList(answers);
  }

  public User getCreatedBy() {
    return createdBy;
  }

  // Justification: Méthode appelée automatiquement par JPA via @PreUpdate
  @SuppressWarnings("unused")
  @PreUpdate
  private void onUpdate() {
    this.updatedAt = LocalDateTime.now();
  }
}