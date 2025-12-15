package fr.uge.aicodementor.config;

import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
@SuppressWarnings("unused") // Justification: Instancié automatiquement par JAX-RS
public class NotFoundExceptionMapper implements ExceptionMapper<NotFoundException> {

  public record ErrorDTO(String error, String message) {}

  @Override
  public Response toResponse(NotFoundException exception) {
    return Response.status(Response.Status.NOT_FOUND)
      .type(MediaType.APPLICATION_JSON)
      .entity(new ErrorDTO("NOT_FOUND", exception.getMessage()))
      .build();
  }
}