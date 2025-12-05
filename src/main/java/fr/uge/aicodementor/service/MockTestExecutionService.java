/*package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class MockTestExecutionService implements TestExecutionService {

  @Override
  public SubmissionResultDTO executeCode(String studentCode, Exercise exercise) {
    try {
      Thread.sleep(2000); // Simulation attente
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    List<SubmissionResultDTO.TestResultDTO> testResults = new ArrayList<>();
    int passedCount = 0;
    List<TestCase> testCases = exercise.getTestCases();

    for (int i = 0; i < testCases.size(); i++) {
      TestCase tc = testCases.get(i);
      if (i == 0) {
        testResults.add(new SubmissionResultDTO.TestResultDTO(
          tc.getId(),
          true,
          "OK",
          ""
        ));
        passedCount++;
      } else {
        testResults.add(new SubmissionResultDTO.TestResultDTO(
          tc.getId(),
          false,
          "AssertionFailedError: expected: <true> but was: <false>",
          "Indice : Vérifie ton code JUnit (Ceci est un Mock)"
        ));
      }
    }
    if (testCases.isEmpty()) {
      return new SubmissionResultDTO("COMPLETED", "Aucun test défini.", new ArrayList<>());
    }
    String globalStatus = (passedCount == testCases.size()) ? "COMPLETED" : "FAILED";
    String feedback = String.format("%d tests JUnit sur %d ont réussi.", passedCount, testCases.size());

    return new SubmissionResultDTO(globalStatus, feedback, testResults);
  }
}*/