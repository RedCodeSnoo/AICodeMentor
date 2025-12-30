package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.enums.Role;

public record CreateUserDTO(String email, String firstName, String lastName, Role role) {
}