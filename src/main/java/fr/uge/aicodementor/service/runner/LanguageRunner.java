package fr.uge.aicodementor.service.runner;

import fr.uge.aicodementor.dto.SubmissionResultDTO;
import fr.uge.aicodementor.entity.TestCase;

import java.util.List;

@FunctionalInterface
public interface LanguageRunner {
  SubmissionResultDTO execute(String studentCode, List<TestCase> tests);
}