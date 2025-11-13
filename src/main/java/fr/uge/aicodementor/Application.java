package fr.uge.aicodementor;

import fr.uge.aicodementor.llm.LlamaServerStarter;
import io.helidon.microprofile.cdi.Main;
import jakarta.inject.Inject;


public class Application {
  @Inject
  private LlamaServerStarter llamaStarter; // Force l'instanciation

  public static void main(String[] args) {
    io.helidon.microprofile.cdi.Main.main(args);
  }
  //public static void main(String[] args) {

    // new LocalLLMService().testLLMConnection();

    // OllamaInstaller.ensureOllamaInstalled();
    // Server.create().start();

    // Server.builder().build().start();




  //}
}