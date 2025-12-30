package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.enums.Language;

public record CreateExercisePromptDTO(
        String prompt,
        String difficulty,
        Long teacherId,
        Language language
) {
}