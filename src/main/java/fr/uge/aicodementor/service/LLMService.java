package fr.uge.aicodementor.service;

import fr.uge.aicodementor.entity.Language;
import java.util.List;

public interface LLMService extends ExerciseGenerator, ExerciseRefiner, HintProvider, LLMStreamer, ExerciseAssembler {

  record ExerciseContext(
    String description,
    String signature,
    String solutionCode,
    List<String> existingTests,
    Language language
  ) {}
}