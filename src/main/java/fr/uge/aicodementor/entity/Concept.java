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

  public Long getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    var concept = (Concept) o;
    // On compare sur le NOM (clé métier) car l'ID peut être null avant sauvegarde
    return Objects.equals(name, concept.name);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name);
  }
}