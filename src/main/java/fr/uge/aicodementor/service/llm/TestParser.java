package fr.uge.aicodementor.service.llm;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO.TestCaseDTO;
import java.util.List;

@FunctionalInterface
public interface TestParser {
  List<TestCaseDTO> parseTests(String rawCode);
}