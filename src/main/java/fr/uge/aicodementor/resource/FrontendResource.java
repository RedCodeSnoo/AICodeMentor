package fr.uge.aicodementor.resource;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.InputStream;
import java.util.Objects;

@Path("/")
@ApplicationScoped
public class FrontendResource {

  // Charge index.html depuis le JAR
  private InputStream getIndex() {
    return getClass().getResourceAsStream("/META-INF/resources/index.html");
  }

  @GET
  @Path("login")
  @Produces(MediaType.TEXT_HTML)
  public InputStream login() {
    return getIndex();
  }

  @GET
  @Path("register")
  @Produces(MediaType.TEXT_HTML)
  public InputStream register() {
    return getIndex();
  }

  // Intercepte /exercise/{id}
  @GET
  @Path("exercise/{id}")
  @Produces(MediaType.TEXT_HTML)
  public InputStream exercise(@PathParam("id") String id) {
    Objects.requireNonNull(id);
    return getIndex();
  }

  // Intercepte /exercise/{id}/edit
  @GET
  @Path("exercise/{id}/edit")
  @Produces(MediaType.TEXT_HTML)
  public InputStream exerciseEdit(@PathParam("id") String id) {
    Objects.requireNonNull(id);
    return getIndex();
  }
}