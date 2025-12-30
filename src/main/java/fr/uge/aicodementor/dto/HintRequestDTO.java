package fr.uge.aicodementor.dto;

public record HintRequestDTO(
        Long userId,
        Long testCaseId,
        String studentCode,
        String failingTestCode,
        String errorMessage
) {
}