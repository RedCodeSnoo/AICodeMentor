package fr.uge.aicodementor.resource;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.io.InputStream;

@Path("/")
@ApplicationScoped
public class FrontendResource {

  private InputStream getIndex() {
    return getClass().getResourceAsStream("/META-INF/resources/index.html");
  }

  @GET
  @Path("{path: .*}")
  @Produces(MediaType.TEXT_HTML)
  public InputStream serveIndex(@PathParam("path") String path) {
    if (path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".png") || path.endsWith(".ico")) {
      return null;
    }
    return getIndex();
  }
}