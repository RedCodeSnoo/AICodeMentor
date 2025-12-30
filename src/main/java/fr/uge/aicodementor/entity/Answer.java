package fr.uge.aicodementor.entity;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "answers")
public class Answer {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @SuppressWarnings("unused") // Justification: Champ géré automatiquement par JPA/Hibernate
  private Long id;

  @Column(columnDefinition = "CLOB", nullable = false)
  private String code;

  @Column(length = 30)
  private String status;

  @Column(columnDefinition = "CLOB")
  private String feedback;

  // Justification: Hibernate doit pouvoir hydrater ce champ via réflexion
  @SuppressWarnings("FieldMayBeFinal")
  @Column(name = "answered_at")
  private LocalDateTime answeredAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User answeredBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  // FIX SPOTBUGS: On garde la protection sur le champ
  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA - Mutable par design")
  private Exercise exercise;

  // Justification: Hibernate injecte sa propre implémentation de List (PersistentBag)
  @SuppressWarnings("FieldMayBeFinal")
  @OneToMany(mappedBy = "answer", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<AnswerResult> results = new ArrayList<>();

  public Answer() {
    this.answeredAt = LocalDateTime.now();
  }

  public Answer(String code, String status, String feedback, User answeredBy, Exercise exercise) {
    this.code = Objects.requireNonNull(code);
    this.status = Objects.requireNonNull(status);
    this.feedback = Objects.requireNonNull(feedback);
    this.answeredBy = Objects.requireNonNull(answeredBy);
    this.exercise = Objects.requireNonNull(exercise);
    this.answeredAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getStatus() {
    return status;
  }

  public String getFeedback() {
    return feedback;
  }

  public LocalDateTime getAnsweredAt() {
    return answeredAt;
  }

  public User getAnsweredBy() {
    return answeredBy;
  }

  public Exercise getExercise() {
    return exercise;
  }

  public List<AnswerResult> getResults() {
    return Collections.unmodifiableList(results);
  }

  public void internalAddResult(AnswerResult result) {
    Objects.requireNonNull(result);
    this.results.add(result);
  }
}