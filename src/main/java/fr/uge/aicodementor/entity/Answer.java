package fr.uge.aicodementor.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "answers")
public final class Answer {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private final Long id;

  @Column(columnDefinition = "CLOB", nullable = false)
  private final String code;

  @Column(length = 30)
  private String status;

  @Column(columnDefinition = "CLOB")
  private String feedback;

  @Column(name = "answered_at")
  private final LocalDateTime answeredAt;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answered_by", nullable = false)
  private User answeredBy;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  private Exercise exercise;

  @JsonIgnore
  @OneToMany(mappedBy = "answer", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<AnswerResult> results = new ArrayList<>();

  public Answer() {
    this.id = null;
    this.answeredAt = null;
    this.code = null;
    this.answeredBy = null;
    this.exercise = null;
    super();
  }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "Entité JPA : identité de l'objet requise")
  public Answer(String code, String status, String feedback,
                User answeredBy, Exercise exercise) {
    this.id = null;
    this.code = Objects.requireNonNull(code);
    this.status = Objects.requireNonNull(status);
    this.feedback = Objects.requireNonNull(feedback);
    this.answeredBy = Objects.requireNonNull(answeredBy);
    this.exercise = Objects.requireNonNull(exercise);
    this.answeredAt = LocalDateTime.now();
    super();
  }

  public Long getId() { return id; }
  public String getCode() { return code; }
  public String getStatus() { return status; }
  public String getFeedback() { return feedback; }
  public LocalDateTime getAnsweredAt() { return answeredAt; }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA : identité de l'objet requise")
  public User getAnsweredBy() { return answeredBy; }

  @SuppressFBWarnings(value = "EI_EXPOSE_REP", justification = "Entité JPA : identité de l'objet requise")
  public Exercise getExercise() { return exercise; }

  public List<AnswerResult> getResults() { return new ArrayList<>(results); }

  public void setStatus(String status) { this.status = Objects.requireNonNull(status); }
  public void setFeedback(String feedback) { this.feedback = Objects.requireNonNull(feedback); }

  public void internalAddResult(AnswerResult result) {
    Objects.requireNonNull(result);
    this.results.add(result);
  }
}