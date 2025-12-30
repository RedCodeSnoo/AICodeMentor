module fr.uge.aicodementor {
  // MODULES STANDARDS
  requires java.sql;
  requires java.logging;
  requires java.compiler;

  // FRAMEWORK - Jakarta
  requires jakarta.ws.rs;
  requires jakarta.persistence;
  requires jakarta.transaction;
  requires jakarta.inject;
  requires jakarta.cdi;
  requires jakarta.annotation;

  requires io.helidon.microprofile.cdi;
  requires microprofile.openapi.api;
  requires microprofile.config.api;

  // JACKSON
  requires transitive com.fasterxml.jackson.databind;
  requires com.fasterxml.jackson.jakarta.rs.json;
  requires com.fasterxml.jackson.datatype.jsr310;

  // JUNIT (Nécessaire car utilisé en runtime pour compiler le code étudiant)
  requires org.junit.jupiter.api;
  requires org.junit.platform.engine;
  requires org.junit.platform.launcher;

  // LOGGING
  requires org.slf4j;

  // LLM RUNTIME
  requires llama;  // ← Module automatique

  // ANALYSIS
  requires static com.github.spotbugs.annotations;

  // EXPORTS (API PUBLIQUE)
  exports fr.uge.aicodementor.dto;
  exports fr.uge.aicodementor.enums;

  // OPENS
  opens fr.uge.aicodementor.entity to jakarta.persistence;

  opens fr.uge.aicodementor.repository
    to jakarta.cdi;

  opens fr.uge.aicodementor.service.execution
    to jakarta.cdi;

  opens fr.uge.aicodementor.service.generation
    to jakarta.cdi;

  opens fr.uge.aicodementor.service.runner
    to jakarta.cdi;

  opens fr.uge.aicodementor.service.llm
    to jakarta.cdi;

  opens fr.uge.aicodementor.service.llm.strategy
    to jakarta.cdi;

  opens fr.uge.aicodementor.resources
    to jakarta.cdi, jakarta.ws.rs;

  opens fr.uge.aicodementor.config
    to jakarta.cdi;

  opens fr.uge.aicodementor.enums
    to jakarta.persistence;
}