package fr.uge.aicodementor.entity;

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

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answered_by", nullable = false)
  private final User answeredBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "exercise_id", nullable = false)
  private final Exercise exercise;

  @OneToMany(mappedBy = "answer", cascade = CascadeType.ALL, orphanRemoval = true)
  private final List<AnswerResult> results = new ArrayList<>();

  public Answer() { // for JPA
    this.id = null;
    this.answeredAt = null;
    this.code = null;
    this.answeredBy = null;
    this.exercise = null;
  }

  public Answer(String code, String status, String feedback,
                User answeredBy, Exercise exercise) {
    this.id = null;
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
}