package fr.uge.aicodementor.config;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.logging.Level;
import java.util.logging.Logger;

@Provider
@SuppressWarnings("unused") // Justification: Instancié automatiquement par JAX-RS
public class GlobalExceptionMapper implements ExceptionMapper<Throwable> {

  private static final Logger LOGGER = Logger.getLogger(GlobalExceptionMapper.class.getName());

  public record ErrorDTO(String error, String message) {}

  @Override
  public Response toResponse(Throwable exception) {
    LOGGER.log(Level.SEVERE, "Erreur non gérée interceptée par GlobalExceptionMapper", exception);
    return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
      .type(MediaType.APPLICATION_JSON)
      .entity(new ErrorDTO("INTERNAL_ERROR", "Une erreur interne inattendue est survenue."))
      .build();
  }
}