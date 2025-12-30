package fr.uge.aicodementor.dto;

public record CreateAnswerDTO(
        String code,
        String status,
        String feedback,
        Long answeredById,
        Long exerciseId
) {
}