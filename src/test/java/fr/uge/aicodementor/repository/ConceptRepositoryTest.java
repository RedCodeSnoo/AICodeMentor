package fr.uge.aicodementor.repository;

import fr.uge.aicodementor.entity.Concept;
import io.helidon.microprofile.testing.junit5.HelidonTest;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@HelidonTest
class ConceptRepositoryTest {

  @Inject
  ConceptRepository repository;

  // Vérifie que l'on peut sauvegarder un concept et le retrouver via son nom exact.
  @Test
  @Transactional
  void shouldSaveAndFindConceptByName() {
    var newConcept = new Concept("Polymorphisme");
    repository.save(newConcept);

    assertNotNull(newConcept.getId());

    var found = repository.findByName("Polymorphisme");

    assertTrue(found.isPresent());
    assertEquals("Polymorphisme", found.get().getName());
    assertEquals(newConcept.getId(), found.get().getId());
  }

  // Vérifie que la recherche par nom retourne un Optional vide si le concept n'existe pas.
  @Test
  void shouldReturnEmptyForUnknownConcept() {
    var found = repository.findByName("Inexistant");
    assertTrue(found.isEmpty());
  }
}