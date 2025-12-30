package fr.uge.aicodementor.service.llm;

import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;
import de.kherud.llama.args.LogFormat;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

@ApplicationScoped
public class LlamaClient {

  private static final Logger logger = LoggerFactory.getLogger(LlamaClient.class);
  private static final int POOL_SIZE = 2;
  private static final int MAX_RETRIES = 3;
  private final BlockingQueue<LlamaModel> pool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> activeModels = new ArrayList<>();
  private final ReentrantLock lifecycleLock = new ReentrantLock();
  @Inject
  @ConfigProperty(name = "llm.model.path", defaultValue = "./models/qwen.gguf")
  // Le chemin absolu vers le fichier du modèle
  @SuppressWarnings("unused")
  private String modelPath;

  @PostConstruct
  public void init() {
    logger.info("🔥 [LLM] Init pool ({}) : {}", POOL_SIZE, modelPath);
    LlamaModel.setLogger(LogFormat.TEXT, (level, message) -> {
      if ("ERROR".equals(level.name()) || "WARN".equals(level.name())) {
        logger.warn("LLAMA: {}", message.trim());
      }
    });

    for (var i = 0; i < POOL_SIZE; i++) {
      createAndRegisterModel(i);
    }
  }

  private void createAndRegisterModel(int index) {
    try {
      var parameters = new ModelParameters().setModel(modelPath).setGpuLayers(999);
      var model = new LlamaModel(parameters);
      pool.add(model);
      activeModels.add(model);
      logger.info("✅ Instance {} chargée (Mode GPU).", (index + 1));
    } catch (RuntimeException e) {
      logger.warn("⚠️ Echec GPU pour instance {}. Tentative CPU...", (index + 1));
      createCpuFallback(index);
    }
  }

  private void createCpuFallback(int index) {
    try {
      var parameters = new ModelParameters().setModel(modelPath).setGpuLayers(0);
      var model = new LlamaModel(parameters);
      pool.add(model);
      activeModels.add(model);
      logger.info("✅ Instance {} chargée (Mode CPU).", (index + 1));
    } catch (RuntimeException e) {
      logger.error("❌ Echec critique chargement instance {}", (index + 1), e);
      throw new IllegalStateException("Impossible de charger le modèle LLM", e);
    }
  }

  @PreDestroy
  public void destroy() {
    lifecycleLock.lock();
    try {
      if (activeModels.isEmpty()) return;
      logger.info("🛑 Arrêt du service LLM...");
      activeModels.forEach(LlamaModel::close);
      activeModels.clear();
      pool.clear();
    } finally {
      lifecycleLock.unlock();
    }
  }

  public String generate(String systemPrompt, String userPrompt, int maxTokens, float temperature) {
    var formattedPrompt = formatChatPrompt(systemPrompt, userPrompt);
    return executeInference(formattedPrompt, maxTokens, temperature, null);
  }

  public void stream(String systemPrompt, String userPrompt, float temperature, Consumer<String> onToken) {
    var formattedPrompt = formatChatPrompt(systemPrompt, userPrompt);
    executeInference(formattedPrompt, 4096, temperature, onToken);
  }

  private String formatChatPrompt(String systemPrompt, String userPrompt) {
    return String.format("<|im_start|>system%n%s<|im_end|>%n<|im_start|>user%n%s<|im_end|>%n<|im_start|>assistant%n", systemPrompt, userPrompt);
  }

  private String executeInference(String prompt, int maxTokens, float temperature, Consumer<String> tokenCallback) {
    LlamaModel model = null;
    try {
      model = pool.take();
      return runModelGeneration(model, prompt, maxTokens, temperature, tokenCallback);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interruption pendant l'attente d'un modèle LLM", e);
    } finally {
      if (model != null && !pool.offer(model)) {
        logger.warn("⚠️ Erreur : Impossible de remettre le modèle dans le pool (Overflow)");
      }
    }
  }

  private String runModelGeneration(LlamaModel model, String prompt, int maxTokens, float temperature, Consumer<String> callback) {
    var args = new InferenceParameters(prompt).setNPredict(maxTokens).setTemperature(temperature).setStopStrings("<|im_end|>");
    RuntimeException lastException = null;
    for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
      if (Thread.currentThread().isInterrupted()) {
        throw new IllegalStateException("Génération interrompue par le système", new InterruptedException());
      }
      try {
        var result = generateAttempt(model, args, callback);
        if (!result.isEmpty()) return result;
        logger.warn("⚠️ Tentative {}/{} : Réponse vide. Nouvelle tentative...", attempt, MAX_RETRIES);
      } catch (RuntimeException e) {
        if (isInterruptionError(e)) {
          logger.warn("🛑 Arrêt demandé par l'utilisateur (Pas de retry).");
          throw e;
        }
        if (isConnectionError(e)) {
          logger.warn("🛑 Le client s'est déconnecté (Flux interrompu). Arrêt immédiat de la génération.");
          throw e;
        }
        lastException = e;
        logger.warn("⚠️ Tentative {}/{} : Erreur technique ({}).", attempt, MAX_RETRIES, e.getMessage());
      }
    }
    throw new IllegalStateException("Echec LLM après " + MAX_RETRIES + " tentatives.", lastException);
  }

  private String generateAttempt(LlamaModel model, InferenceParameters args, Consumer<String> callback) {
    var responseBuilder = new StringBuilder();
    for (var output : model.generate(args)) {
      if (Thread.currentThread().isInterrupted()) {
        throw new RuntimeException("INTERRUPTED");
      }

      var tokenText = output.toString();
      if (callback != null) callback.accept(tokenText);
      responseBuilder.append(tokenText);
    }
    return responseBuilder.toString().trim();
  }

  private boolean isInterruptionError(RuntimeException e) {
    String msg = e.getMessage();
    return msg != null && (msg.contains("INTERRUPTED") || msg.contains("Interrupted") || Thread.currentThread().isInterrupted());
  }

  private boolean isConnectionError(Throwable e) {
    Throwable current = e;
    while (current != null) {
      String msg = current.getMessage();
      if (msg != null) {
        String lowerMsg = msg.toLowerCase();
        if (lowerMsg.contains("broken pipe") ||
                lowerMsg.contains("connection reset") ||
                lowerMsg.contains("stream closed") ||
                lowerMsg.contains("abandonnée")) {
          return true;
        }
      }
      current = current.getCause();
    }
    return false;
  }
}
