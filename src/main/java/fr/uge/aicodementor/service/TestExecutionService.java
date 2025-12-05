package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;

import java.util.List;

public interface TestExecutionService {
  // Pour l'élève
  SubmissionResultDTO executeCode(String studentCode, Exercise exercise);

  // Pour le LLM
  SubmissionResultDTO executeCode(String code, List<TestCase> tests);
}