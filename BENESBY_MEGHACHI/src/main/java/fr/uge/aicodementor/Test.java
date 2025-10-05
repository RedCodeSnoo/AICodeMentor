package fr.uge.aicodementor;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("test")
public class Test {

    @GET
    public static String hello() {
        return "Hello AICodeMentor!";
    }
}
