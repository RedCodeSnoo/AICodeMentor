package fr.uge.aicodementor.service;

import fr.uge.aicodementor.dto.AnswerResponseDTO;
import fr.uge.aicodementor.dto.ExerciseResponseDTO;
import fr.uge.aicodementor.dto.TestCaseResponseDTO;
import fr.uge.aicodementor.dto.UserResponseDTO;
import fr.uge.aicodementor.entity.Answer;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.entity.User;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class MapperService {

  public UserResponseDTO toDto(User user) {
    return new UserResponseDTO(
            user.getId(),
            user.getEmail(),
            user.getFirstName(),
            user.getLastName(),
            user.getRole(),
            user.getCreatedAt()
    );
  }

  public ExerciseResponseDTO toDto(Exercise ex) {
    var userDto = new ExerciseResponseDTO.UserSummaryDTO(
            ex.getCreatedBy().getId(),
            ex.getCreatedBy().getEmail(),
            ex.getCreatedBy().getFirstName(),
            ex.getCreatedBy().getLastName()
    );

    var conceptsDto = ex.getConcepts().stream()
            .map(c -> new ExerciseResponseDTO.ConceptDTO(c.getId(), c.getName()))
            .toList();

    return new ExerciseResponseDTO(
            ex.getId(),
            ex.getTitle(),
            ex.getDescription(),
            ex.getDifficulty(),
            ex.getLanguage(),
            ex.getFunctionSignature(),
            ex.getSolutionCode(),
            ex.isPublished(),
            ex.getCreatedAt(),
            ex.getUpdatedAt(),
            userDto,
            conceptsDto
    );
  }

  public TestCaseResponseDTO toDto(TestCase tc) {
    return new TestCaseResponseDTO(
            tc.getId(),
            tc.getJunitCode(),
            tc.getOrderIndex(),
            tc.isVisible(),
            tc.getExercise().getId()
    );
  }

  public AnswerResponseDTO toDto(Answer answer) {
    var userDto = new AnswerResponseDTO.UserSummaryDTO(
            answer.getAnsweredBy().getId(),
            answer.getAnsweredBy().getEmail(),
            answer.getAnsweredBy().getFirstName() + " " + answer.getAnsweredBy().getLastName()
    );

    var resultsDto = answer.getResults().stream()
            .map(r -> new AnswerResponseDTO.ResultDTO(r.isPassed(), r.getMessage(), r.getHint(), r.getExecutionTimeMs()))
            .toList();

    return new AnswerResponseDTO(
            answer.getId(),
            answer.getCode(),
            answer.getStatus(),
            answer.getFeedback(),
            answer.getAnsweredAt(),
            answer.getExercise().getId(),
            userDto,
            resultsDto
    );
  }
}