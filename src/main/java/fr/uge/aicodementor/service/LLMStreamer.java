package fr.uge.aicodementor.service;

import fr.uge.aicodementor.entity.Language;
import java.util.function.Consumer;

@FunctionalInterface
public interface LLMStreamer {
  void stream(GenerationStep step, String input, Language language, Consumer<String> onToken);
}