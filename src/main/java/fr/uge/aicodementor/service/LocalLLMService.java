package fr.uge.aicodementor.service;

import de.kherud.llama.InferenceParameters;
import de.kherud.llama.LlamaModel;
import de.kherud.llama.ModelParameters;

import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class LocalLLMService implements LLMService {

  private final LlamaModel model;

  public LocalLLMService() {
    try {
      var modelParams = new ModelParameters().setModel("./models/qwen.gguf");

      this.model = new LlamaModel(modelParams);

    } catch (Exception e) {
      throw new IllegalStateException("Impossible de charger Qwen.gguf", e);
    }
  }

  @Override
  public LLMGenerationResultDTO generateExercise(String prompt) {

    // Contexte initial similaire à ton exemple
    String conversation = """
        System: Tu génères un exercice de programmation et tu réponds UNIQUEMENT avec un JSON strict :
        {
          "title": "...",
          "description": "...",
          "difficulty": "EASY|MEDIUM|HARD",
          "language": "JAVA|PYTHON|C",
          "functionSignature": "...",
          "solutionCode": "...",
          "testCases": [
            { "input": "...", "expectedOutput": "...", "visible": true }
          ]
        }
        Ne réponds jamais en dehors du JSON.
        User: %s
        Llama:
        """.formatted(prompt);

    var infer = new InferenceParameters(conversation)
      .setTemperature(0.7f)
      .setPenalizeNl(true)
      .setStopStrings("User:");

    StringBuilder rawOutput = new StringBuilder();
    for (var chunk : model.generate(infer)) {
      rawOutput.append(chunk.toString());
    }

    String result = rawOutput.toString().trim();

    // Nettoyage de sécurité (si le modèle ajoute "Llama:", "```", etc.)
    result = result
      .replace("Llama:", "")
      .replace("```json", "")
      .replace("```", "")
      .trim();
// Extraction du JSON strict (entre { ... })
    int start = result.indexOf('{');
    int end = result.lastIndexOf('}');
    if (start < 0 || end < 0 || end <= start) {
      throw new RuntimeException("Le modèle n’a pas renvoyé de JSON valide : " + result);
    }

    String json = result.substring(start, end + 1);

    // Parsing JSON → DTO
    var jsonObj = new org.json.JSONObject(json);

    var title = jsonObj.getString("title");
    var description = jsonObj.getString("description");
    var difficulty = jsonObj.getString("difficulty");
    var language = jsonObj.getString("language");
    var functionSignature = jsonObj.getString("functionSignature");
    var solutionCode = jsonObj.getString("solutionCode");

    var testCasesJson = jsonObj.getJSONArray("testCases");

    var testCases = new java.util.ArrayList<LLMGenerationResultDTO.TestCaseDTO>();

    for (int i = 0; i < testCasesJson.length(); i++) {
      var t = testCasesJson.getJSONObject(i);
      testCases.add(new LLMGenerationResultDTO.TestCaseDTO(
        t.getString("input"),
        t.getString("expectedOutput"),
        t.optBoolean("visible", true)
      ));
    }

    // Construction de l’objet final DTO
    return new LLMGenerationResultDTO(
      title,
      description,
      difficulty,
      language,
      functionSignature,
      solutionCode,
      testCases
    );
  }

  @PreDestroy
  public void close() {
    model.close();
  }
}
