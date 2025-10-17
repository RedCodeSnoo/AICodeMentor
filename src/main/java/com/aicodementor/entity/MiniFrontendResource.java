package com.aicodementor.entity;

import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

import java.io.InputStream;

@Path("/")
public class MiniFrontendResource {

  @GET
  @Produces(MediaType.TEXT_HTML)
  public Response index() {
    InputStream page = getClass().getResourceAsStream("/web/index.html");
    if (page == null) {
      return Response.status(Response.Status.NOT_FOUND).build();
    }
    return Response.ok(page).build();
  }
}
