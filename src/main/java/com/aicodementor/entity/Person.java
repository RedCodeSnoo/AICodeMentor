package com.aicodementor.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "person")
public class Person {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String nom;
  private String prenom;

  public Person() {}
  public Person(String nom, String prenom) {
    this.nom = nom;
    this.prenom = prenom;
    super();
  }

  public Long getId() { return id; }
  public String getNom() { return nom; }
  public String getPrenom() { return prenom; }

  public void setId(Long id) { this.id = id; }
  public void setNom(String nom) { this.nom = nom; }
  public void setPrenom(String prenom) { this.prenom = prenom; }
}
