package fr.uge.aicodementor;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

@ApplicationScoped
@Path("/test")
public class Test {

  @GET
  @Produces(MediaType.APPLICATION_JSON)
  @Operation(
    summary = "Dit bonjour",
    description = "Renvoie un message de salutation simple pour tester"
  )
  @APIResponse(
    responseCode = "200",
    description = "Message de salutation"
  )
  public String hello() {
    return "Hello AICodeMentor!";
  }
}