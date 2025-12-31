package fr.uge.aicodementor.config;

import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExceptionMappersTest {

  // Vérifie qu'une NotFoundException est correctement transformée en réponse JSON 404 avec le message spécifique.
  @Test
  void shouldMapNotFoundExceptionTo404() {
    var notFoundMapper = new NotFoundExceptionMapper();
    var errorMessage = "Resource not found";
    var originalException = new NotFoundException(errorMessage);

    try (var response = notFoundMapper.toResponse(originalException)) {
      assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
      assertNotNull(response.getEntity());

      var errorBody = (NotFoundExceptionMapper.ErrorDTO) response.getEntity();
      assertEquals("NOT_FOUND", errorBody.error());
      assertEquals(errorMessage, errorBody.message());
    }
  }

  // Vérifie que toute RuntimeException non gérée est interceptée globalement et transformée en réponse JSON 500 générique.
  @Test
  void shouldMapGenericExceptionTo500() {
    var globalMapper = new GlobalExceptionMapper();
    var unexpectedException = new RuntimeException("Unexpected system failure");

    try (var response = globalMapper.toResponse(unexpectedException)) {
      assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), response.getStatus());
      assertNotNull(response.getEntity());

      var errorBody = (GlobalExceptionMapper.ErrorDTO) response.getEntity();
      assertEquals("INTERNAL_ERROR", errorBody.error());
      assertEquals("Une erreur interne inattendue est survenue.", errorBody.message());
    }
  }
}