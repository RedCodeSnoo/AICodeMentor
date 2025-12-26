package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConceptTest {

  // Teste la création d'un concept valide et vérifie que le nom est bien stocké
  @Test
  void testCreateValidConcept() {
    var name = "name";
    var concept = new Concept(name);

    assertNull(concept.getId());
    assertEquals(name, concept.getName());
  }

  // Teste que le constructeur par défaut (obligatoire pour JPA) permet d'instancier l'objet sans erreur
  @Test
  void testDefaultConstructor() {
    var concept = new Concept();

    assertNull(concept.getId());
    assertNull(concept.getName());
  }

  @Test
  void testEqualsAndHashCode() {
    var c1 = new Concept("Boucles");
    var c2 = new Concept("Boucles");
    var c3 = new Concept("Tableaux");

    assertEquals(c1, c2);
    assertNotEquals(c1, c3);

    assertEquals(c1.hashCode(), c2.hashCode());
  }

  // Teste que le constructeur rejette un nom null pour garantir l'intégrité des données
  @Test
  void testConstructorRejectNull() {
    assertThrows(NullPointerException.class, () -> new Concept(null));
  }
}