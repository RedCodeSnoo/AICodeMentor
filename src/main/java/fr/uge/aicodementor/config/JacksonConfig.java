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
@SuppressWarnings("unused") // Justification: Instancié automatiquement par JAX-RS pour configurer Jackson
public class JacksonConfig extends JacksonJsonProvider {

  public JacksonConfig() {
    ObjectMapper mapper = new ObjectMapper();
    mapper.registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    setMapper(mapper);
  }
}