package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

@FunctionalInterface
public interface ExerciseAssembler {
  LLMGenerationResultDTO assemble(String jsonSkeleton, String solutionCode, String testsCode);
}