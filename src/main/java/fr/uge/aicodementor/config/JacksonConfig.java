package fr.uge.aicodementor.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.jakarta.rs.json.JacksonJsonProvider;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;

@Provider
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class JacksonConfig extends JacksonJsonProvider {

  public JacksonConfig() {
    super();
    ObjectMapper mapper = new ObjectMapper();

    // 1. Activer le module pour les dates Java 8 (LocalDateTime, etc.)
    mapper.registerModule(new JavaTimeModule());

    // 2. (Optionnel mais recommandé) Écrire les dates au format ISO-8601 ("2023-12-04T21:00:00")
    // au lieu de tableaux d'entiers ([2023, 12, 4, 21, 0])
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    setMapper(mapper);
  }
}