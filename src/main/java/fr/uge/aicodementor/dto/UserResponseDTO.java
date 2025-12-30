package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.enums.Role;

import java.time.LocalDateTime;

public record UserResponseDTO(
        Long id,
        String email,
        String firstName,
        String lastName,
        Role role,
        LocalDateTime createdAt
) {
}