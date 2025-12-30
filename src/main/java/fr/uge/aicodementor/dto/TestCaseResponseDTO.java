package fr.uge.aicodementor.dto;

public record TestCaseResponseDTO(
        Long id,
        String junitCode,
        int orderIndex,
        boolean visible,
        Long exerciseId
) {

}