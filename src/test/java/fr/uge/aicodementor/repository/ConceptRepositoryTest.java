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

  @Test
  @Transactional
  void testSaveAndFindByName() {
    var newConcept = new Concept("Polymorphisme");
    repository.save(newConcept);

    assertNotNull(newConcept.getId());

    var found = repository.findByName("Polymorphisme");

    assertTrue(found.isPresent());
    assertEquals("Polymorphisme", found.get().getName());
    assertEquals(newConcept.getId(), found.get().getId());
  }

  @Test
  void testFindByNameNotFound() {
    var found = repository.findByName("Inexistant");
    assertTrue(found.isEmpty());
  }
}