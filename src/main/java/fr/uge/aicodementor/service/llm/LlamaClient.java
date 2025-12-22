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
  private static final int POOL_SIZE = 1;

  @Inject
  @ConfigProperty(name = "llm.model.path", defaultValue = "./models/qwen.gguf")
  private String modelPath;

  private final BlockingQueue<LlamaModel> pool = new ArrayBlockingQueue<>(POOL_SIZE);
  private final List<LlamaModel> allModels = new ArrayList<>();
  private final ReentrantLock lock = new ReentrantLock();

  @PostConstruct
  public void init() {
    logger.info("🔥 [LLM] Init pool ({}) : {}", POOL_SIZE, modelPath);
    LlamaModel.setLogger(LogFormat.TEXT, (lvl, msg) -> {
      if ("ERROR".equals(lvl.name()) || "WARN".equals(lvl.name())) {
        logger.warn("LLAMA: {}", msg.trim());
      }
    });

    for (var i = 0; i < POOL_SIZE; i++) {
      createAndAddModel(i);
    }
  }

  private void createAndAddModel(int index) {
    try {
      var m = new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(999));
      pool.add(m);
      allModels.add(m);
      logger.info("✅ Instance {} (GPU).", (index + 1));
    } catch (Exception e) {
      logger.warn("⚠️ CPU fallback pour instance {}", (index + 1));
      pool.add(new LlamaModel(new ModelParameters().setModel(modelPath).setGpuLayers(0)));
      allModels.add(pool.peek());
    }
  }

  @PreDestroy
  public void destroy() {
    lock.lock();
    try {
      if (allModels.isEmpty()) return;
      logger.info("🛑 Arrêt LLM...");
      allModels.forEach(LlamaModel::close);
      allModels.clear();
      pool.clear();
    } finally {
      lock.unlock();
    }
  }

  public String generate(String systemPrompt, String userPrompt, int maxTokens, float temperature) {
    var fullPrompt = buildPrompt(systemPrompt, userPrompt);
    try {
      return queryDirect(fullPrompt, maxTokens, temperature, null);
    } catch (Exception e) {
      throw new RuntimeException("Erreur génération LLM", e);
    }
  }

  public void stream(String systemPrompt, String userPrompt, Consumer<String> onToken) {
    var fullPrompt = buildPrompt(systemPrompt, userPrompt);
    try {
      queryDirect(fullPrompt, 4096, 0.4f, onToken);
    } catch (Exception e) {
      throw new RuntimeException("Erreur streaming LLM", e);
    }
  }

  private String buildPrompt(String sys, String usr) {
    return String.format("<|im_start|>system\n%s<|im_end|>\n<|im_start|>user\n%s<|im_end|>\n<|im_start|>assistant\n", sys, usr);
  }

  private String queryDirect(String prompt, int max, float temp, Consumer<String> onToken) throws Exception {
    var m = pool.take();
    var fullResponse = new StringBuilder();
    try {
      var params = new InferenceParameters(prompt).setNPredict(max).setTemperature(temp);
      for (var output : m.generate(params)) {
        var text = output.toString();
        if (onToken != null) onToken.accept(text);
        fullResponse.append(text);
      }
      return fullResponse.toString();
    } finally {
      if (!pool.offer(m)) logger.warn("⚠️ Pool overflow");
    }
  }
}