package fr.uge.aicodementor.service.execution;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;

import java.util.List;

public interface TestExecutionService {
  SubmissionResultDTO executeCode(String code, List<TestCase> tests);
}