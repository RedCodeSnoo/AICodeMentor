package fr.uge.aicodementor.config;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Provider
@SuppressWarnings("unused") // Justification: Instancié automatiquement par JAX-RS
public class GlobalExceptionMapper implements ExceptionMapper<Throwable> {
  private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionMapper.class);

  @Override
  public Response toResponse(Throwable exception) {
    logger.error("Erreur non geree interceptee : {}", exception.getMessage(), exception);
    return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
            .type(MediaType.APPLICATION_JSON)
            .entity(new ErrorDTO("INTERNAL_ERROR", "Une erreur interne inattendue est survenue."))
            .build();
  }

  public record ErrorDTO(String error, String message) {
  }
}