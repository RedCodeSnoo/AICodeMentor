package fr.uge.aicodementor.service.llm.strategy;

public record LanguageStrategy(
        SolutionPromptProvider solutionProvider,
        TestPromptProvider testProvider,
        TestParser parser,
        ModificationPromptProvider modifier,
        CodeCleaner cleaner
) {
}