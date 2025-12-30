package fr.uge.aicodementor.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;
import org.eclipse.microprofile.openapi.annotations.OpenAPIDefinition;
import org.eclipse.microprofile.openapi.annotations.info.Info;
import org.eclipse.microprofile.openapi.annotations.servers.Server;

@ApplicationScoped
@ApplicationPath("/api")
// Justification: Classe de configuration détectée et chargée automatiquement par le serveur JAX-RS au démarrage
@SuppressWarnings("unused")
@OpenAPIDefinition(
        info = @Info(
                title = "AICodeMentor API",
                version = "1.0.0",
                description = "API pour AICodeMentor"
        ),
        servers = @Server(url = "http://localhost:7001")
)
public class ApplicationConfig extends Application {
}