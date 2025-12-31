package fr.uge.aicodementor.entity;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class EnumsTest {

  // Vérifie que l'ordre des difficultés est respecté (important pour le tri des exercices).
  @Test
  void shouldRespectDifficultyOrder() {
    //noinspection ConstantValue
    assertTrue(Difficulty.L1.compareTo(Difficulty.L2) < 0);
    //noinspection ConstantValue
    assertTrue(Difficulty.L2.compareTo(Difficulty.L3) < 0);
    //noinspection ConstantValue
    assertTrue(Difficulty.L3.compareTo(Difficulty.M1) < 0);
    //noinspection ConstantValue
    assertTrue(Difficulty.M1.compareTo(Difficulty.M2) < 0);
  }

  // Vérifie que les rôles requis par l'application existent.
  @Test
  void shouldContainRequiredRoles() {
    assertNotNull(Role.valueOf("STUDENT"));
    assertNotNull(Role.valueOf("TEACHER"));
  }

  // Vérifie que tous les langages définis sont valides (non nuls).
  @ParameterizedTest
  @EnumSource(Language.class)
  void shouldContainValidLanguages(Language language) {
    assertNotNull(language);
  }

  // Vérifie que l'enum rejette un nom de langage invalide.
  @Test
  void shouldThrowExceptionForInvalidLanguage() {
    assertThrows(IllegalArgumentException.class, () -> Language.valueOf("RUBY"));
  }
}