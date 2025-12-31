package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConceptTest {

  // Vérifie la création d'un concept valide et vérifie que le nom est bien stocké.
  @Test
  void shouldCreateValidConceptWithCorrectName() {
    var name = "name";
    var concept = new Concept(name);

    assertNull(concept.getId());
    assertEquals(name, concept.getName());
  }

  // Vérifie que le constructeur par défaut instancie l'objet sans erreur.
  @Test
  void shouldInitializeDefaultConstructorCorrectly() {
    var concept = new Concept();

    assertNull(concept.getId());
    assertNull(concept.getName());
  }

  // Vérifie le contrat equals et hashCode basé sur le nom du concept.
  @Test
  void shouldRespectEqualsAndHashCodeContract() {
    var concept1 = new Concept("Boucles");
    var concept2 = new Concept("Boucles");
    var concept3 = new Concept("Tableaux");

    assertEquals(concept1, concept2);
    assertNotEquals(concept1, concept3);
    assertEquals(concept1.hashCode(), concept2.hashCode());
  }

  // Vérifie que le constructeur rejette un nom null.
  @Test
  void shouldThrowNullPointerExceptionWhenCreatingConceptWithNullName() {
    assertThrows(NullPointerException.class, () -> new Concept(null));
  }
}