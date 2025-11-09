package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.Exercise;

public interface TestExecutionService {
  SubmissionResultDTO executeCode(String studentCode, Exercise exercise);
}