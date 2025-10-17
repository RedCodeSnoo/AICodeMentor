package com.aicodementor.entity;

import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

@Path("/person")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PersonResource {

  @Inject
  PersonService service;

  @POST
  public Person create(Person person) {
    return service.save(person.getNom(), person.getPrenom());
  }

  @GET
  public List<Person> getAll() {
    return service.findAll();
  }
}
