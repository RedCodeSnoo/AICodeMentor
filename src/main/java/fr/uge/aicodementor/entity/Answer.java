package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "answers")
public class Answer {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(columnDefinition = "TEXT", nullable = false)
  private String code;

  @Column(length = 30)
  private String status;

  @Column(columnDefinition = "TEXT")
  private String feedback;

  @Column(name = "answered_at")
  private LocalDateTime answeredAt = LocalDateTime.now();

  @ManyToOne
  @JoinColumn(name = "answered_by", nullable = false)
  private User answeredBy;

  @ManyToOne
  @JoinColumn(name = "exercise_id", nullable = false)
  private Exercise exercise;

  @OneToMany(mappedBy = "answer", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<AnswerResult> results = new ArrayList<>();

  public Answer() {
  }

  public Answer(String code, String status, String feedback, User answeredBy, Exercise exercise) {
    this.code = Objects.requireNonNull(code);
    this.status = Objects.requireNonNull(status);
    this.feedback = Objects.requireNonNull(feedback);
    this.answeredBy = Objects.requireNonNull(answeredBy);
    this.exercise = Objects.requireNonNull(exercise);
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
    return new ArrayList<>(results);
  }

  public void setCode(String code) {
    Objects.requireNonNull(code);
    this.code = code;
  }

  public void setStatus(String status) {
    Objects.requireNonNull(status);
    this.status = status;
  }

  public void setFeedback(String feedback) {
    Objects.requireNonNull(feedback);
    this.feedback = feedback;
  }

  public void setAnsweredAt(LocalDateTime answeredAt) {
    Objects.requireNonNull(answeredAt);
    this.answeredAt = answeredAt;
  }

  public void setAnsweredBy(User answeredBy) {
    Objects.requireNonNull(answeredBy);
    this.answeredBy = answeredBy;
  }

  public void setExercise(Exercise exercise) {
    Objects.requireNonNull(exercise);
    this.exercise = exercise;
  }

  public void addResult(AnswerResult result) {
    Objects.requireNonNull(result);
    results.add(result);
  }
}
