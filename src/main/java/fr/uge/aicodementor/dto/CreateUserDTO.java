package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Role;

public record CreateUserDTO(String email, String firstName, String lastName, Role role) {
}