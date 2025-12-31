package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.enums.Difficulty;
import fr.uge.aicodementor.enums.Language;
import fr.uge.aicodementor.enums.Role;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class DtoCoverageTest {

  // Vérifie que AnswerResponseDTO initialise une liste vide si la liste de résultats est nulle.
  @Test
  void shouldInitializeEmptyResultsListInAnswerResponseDTO() {
    var userSummary = new AnswerResponseDTO.UserSummaryDTO(1L, "test@test.fr", "John Doe");
    var emptyDto = new AnswerResponseDTO(1L, "code", "SUCCESS", "Good", LocalDateTime.now(), 10L, userSummary, null);

    assertNotNull(emptyDto.results());
    assertTrue(emptyDto.results().isEmpty());
  }

  // Vérifie que ExerciseResponseDTO initialise une liste vide si la liste de concepts est nulle.
  @Test
  void shouldInitializeEmptyConceptsListInExerciseResponseDTO() {
    var userSummary = new ExerciseResponseDTO.UserSummaryDTO(1L, "prof@u.fr", "Prof", "X");
    var emptyDto = new ExerciseResponseDTO(
      1L, "Title", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", true,
      LocalDateTime.now(), LocalDateTime.now(), userSummary, null
    );

    assertNotNull(emptyDto.concepts());
    assertTrue(emptyDto.concepts().isEmpty());
  }

  // Vérifie que LLMGenerationResultDTO initialise des listes vides pour les concepts et les cas de test s'ils sont nuls.
  @Test
  void shouldInitializeEmptyListsInLLMGenerationResultDTO() {
    var emptyDto = new LLMGenerationResultDTO(
      "Title", "Desc", "L1", "JAVA", "sig", "sol", null, null
    );

    assertNotNull(emptyDto.concepts());
    assertTrue(emptyDto.concepts().isEmpty());
    assertNotNull(emptyDto.testCases());
    assertTrue(emptyDto.testCases().isEmpty());
  }

  // Vérifie que StudentStatsDTO initialise des maps vides si elles sont fournies nulles.
  @Test
  void shouldInitializeEmptyMapsInStudentStatsDTO() {
    var emptyDto = new StudentStatsDTO(
      10, 5, 20, 50.0, 2.5, 3, 1, null, null
    );

    assertNotNull(emptyDto.successByDifficulty());
    assertTrue(emptyDto.successByDifficulty().isEmpty());
    assertNotNull(emptyDto.successByLanguage());
    assertTrue(emptyDto.successByLanguage().isEmpty());
  }

  // Vérifie que SubmissionResultDTO initialise une liste de résultats vide si elle est nulle.
  @Test
  void shouldInitializeEmptyResultsInSubmissionResultDTO() {
    var emptyDto = new SubmissionResultDTO(true, "OK", "Feedback", null);

    assertNotNull(emptyDto.results());
    assertTrue(emptyDto.results().isEmpty());
  }

  // Vérifie que UpdateExerciseDTO initialise des listes vides pour les concepts et les tests si elles sont nulles.
  @Test
  void shouldInitializeEmptyListsInUpdateExerciseDTO() {
    var emptyDto = new UpdateExerciseDTO(
      "Title", "Desc", Difficulty.L1, Language.JAVA, "sig", "sol", true, null, null
    );

    assertNotNull(emptyDto.concepts());
    assertTrue(emptyDto.concepts().isEmpty());
    assertNotNull(emptyDto.testCases());
    assertTrue(emptyDto.testCases().isEmpty());
  }

  // Vérifie que VerifyRequestDTO initialise une liste de codes de test vide si elle est nulle.
  @Test
  void shouldInitializeEmptyTestCodesInVerifyRequestDTO() {
    var emptyDto = new VerifyRequestDTO("solution", null);

    assertNotNull(emptyDto.testCodes());
    assertTrue(emptyDto.testCodes().isEmpty());
  }

  // Vérifie l'instanciation correcte des DTOs simples sans logique de constructeur complexe pour garantir la couverture.
  @Test
  void shouldInstantiateSimpleDtosCorrectly() {
    var createAnswer = new CreateAnswerDTO("code", "PENDING", "Wait", 1L, 2L);
    assertEquals("code", createAnswer.code());

    var createExercise = new CreateExercisePromptDTO("Prompt", "L1", 1L, Language.JAVA);
    assertEquals("Prompt", createExercise.prompt());

    var createUser = new CreateUserDTO("email@u.fr", "First", "Last", Role.STUDENT);
    assertEquals("email@u.fr", createUser.email());

    var hintRequest = new HintRequestDTO(1L, 2L, "code", "test", "err");
    assertEquals("err", hintRequest.errorMessage());

    var refineRequest = new RefineRequestDTO("TITLE", 1L, "Inst", "Content", "Sol", "Sig", "Desc");
    assertEquals("TITLE", refineRequest.targetType());

    var testCaseResponse = new TestCaseResponseDTO(1L, "code", 1, true, 2L);
    assertTrue(testCaseResponse.visible());

    var userResponse = new UserResponseDTO(1L, "e", "f", "l", Role.TEACHER, LocalDateTime.now());
    assertEquals(Role.TEACHER, userResponse.role());
  }

  // Vérifie que les listes passées aux DTOs sont copiées défensivement et rendues immuables.
  @Test
  void shouldEnsureImmutabilityOfListsInDtos() {
    var modifiableList = new ArrayList<String>();
    modifiableList.add("Initial");

    var dto = new VerifyRequestDTO("sol", modifiableList);

    // Modification de la liste originale : le DTO ne doit PAS être impacté
    modifiableList.add("Modified");
    assertEquals(1, dto.testCodes().size());

    // Tentative de modification de la liste du DTO : doit échouer (List.copyOf retourne une liste immuable)
    assertThrows(UnsupportedOperationException.class, () -> dto.testCodes().add("Forbidden"));
  }
}