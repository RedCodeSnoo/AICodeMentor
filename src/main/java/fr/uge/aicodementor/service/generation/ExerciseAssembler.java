package fr.uge.aicodementor.service.generation;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;

@FunctionalInterface
public interface ExerciseAssembler {
  LLMGenerationResultDTO assemble(String jsonSkeleton, String solutionCode, String testsCode);
}