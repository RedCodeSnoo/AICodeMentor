package fr.uge.aicodementor.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.jakarta.rs.json.JacksonJsonProvider;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.ext.Provider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Provider
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@SuppressWarnings("unused") // Justification: Instancié automatiquement par JAX-RS pour configurer Jackson
public class JacksonConfig extends JacksonJsonProvider {
  private static final Logger logger = LoggerFactory.getLogger(JacksonConfig.class);

  public JacksonConfig() {
    logger.info("Configuration de Jackson avec JavaTimeModule effectuee");
    ObjectMapper mapper = new ObjectMapper();
    mapper.registerModule(new JavaTimeModule());
    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    super(mapper);
  }
}