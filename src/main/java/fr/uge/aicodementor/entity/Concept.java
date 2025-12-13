package fr.uge.aicodementor.entity;

import jakarta.persistence.*;
import java.util.Objects;

@Entity
@Table(name = "concepts")
public class Concept {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @SuppressWarnings("unused") // Justification: Champ géré automatiquement par JPA/Hibernate
  private Long id;

  @Column(nullable = false, unique = true, length = 100)
  private String name;

  public Concept() {
  }

  public Concept(String name) {
    this.name = Objects.requireNonNull(name);
  }

  public Long getId() { return id; }
  public String getName() { return name; }
}