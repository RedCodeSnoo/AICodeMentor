package fr.uge.aicodementor;

import fr.uge.aicodementor.service.LocalLLMService;
import fr.uge.aicodementor.service.OllamaInstaller;
import io.helidon.microprofile.server.Server;

public class Main {
  public static void main(String[] args) {

    new LocalLLMService().testLLMConnection();

//    OllamaInstaller.ensureOllamaInstalled();
//    Server.create().start();
  }
}