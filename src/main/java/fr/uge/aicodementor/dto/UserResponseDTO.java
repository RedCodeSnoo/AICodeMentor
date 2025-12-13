package fr.uge.aicodementor.dto;

import fr.uge.aicodementor.entity.Role;
import fr.uge.aicodementor.entity.User;
import java.time.LocalDateTime;

public record UserResponseDTO(
  Long id,
  String email,
  String firstName,
  String lastName,
  Role role,
  LocalDateTime createdAt
) {
  public static UserResponseDTO fromEntity(User user) {
    return new UserResponseDTO(
      user.getId(),
      user.getEmail(),
      user.getFirstName(),
      user.getLastName(),
      user.getRole(),
      user.getCreatedAt()
    );
  }
}