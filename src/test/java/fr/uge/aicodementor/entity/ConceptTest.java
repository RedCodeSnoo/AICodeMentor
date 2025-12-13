package fr.uge.aicodementor.entity;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConceptTest {

    // Teste la création d'un concept valide et vérifie que le nom est bien stocké
    @Test
    void testCreateValidConcept() {
        Concept concept = new Concept("Recursion");

        assertNull(concept.getId());
        assertEquals("Recursion", concept.getName());
    }

    // Teste que le constructeur par défaut (obligatoire pour JPA) permet d'instancier l'objet sans erreur
    @Test
    void testDefaultConstructor() {
        Concept concept = new Concept();

        assertNull(concept.getId());
        assertNull(concept.getName());
    }

    // Teste que le constructeur rejette un nom null pour garantir l'intégrité des données
    @Test
    void testConstructorRejectNull() {
        assertThrows(NullPointerException.class, () -> new Concept(null));
    }
}