package fr.uge.aicodementor.resource;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fr.uge.aicodementor.dto.CreateExercisePromptDTO;
import fr.uge.aicodementor.dto.HintRequestDTO;
import fr.uge.aicodementor.dto.LLMGenerationResultDTO;
import fr.uge.aicodementor.dto.RefineRequestDTO;
import fr.uge.aicodementor.dto.UpdateExerciseDTO;
import fr.uge.aicodementor.entity.Concept;
import fr.uge.aicodementor.entity.Difficulty;
import fr.uge.aicodementor.entity.Exercise;
import fr.uge.aicodementor.entity.Language;
import fr.uge.aicodementor.entity.TestCase;
import fr.uge.aicodementor.repository.ConceptRepository;
import fr.uge.aicodementor.repository.ExerciseRepository;
import fr.uge.aicodementor.repository.TestCaseRepository;
import fr.uge.aicodementor.repository.UserRepository;
import fr.uge.aicodementor.service.LLMService;
import fr.uge.aicodementor.service.LocalLLMService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.parameters.RequestBody;

import java.util.List;
import java.util.stream.Collectors;

@Path("/api/exercises")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ExerciseResource {

  @Inject private ExerciseRepository exerciseRepository;
  @Inject private UserRepository userRepository;
  @Inject private LLMService llmService;
  @Inject private TestCaseRepository testCaseRepository;
  @Inject private ConceptRepository conceptRepository;

  private final ObjectMapper mapper = new ObjectMapper();

  @POST
  @Operation(summary = "Génère un exercice via LLM")
  public Response createExercise(@RequestBody CreateExercisePromptDTO dto) {
    try {
      var result = llmService.generateExercise(dto.prompt());
      return saveExerciseWithTransaction(dto.teacherId(), result);
    } catch (Exception e) {
      return Response.status(500).entity("{\"message\":\"Erreur: " + e.getMessage() + "\"}").build();
    }
  }

  @POST
  @Path("/{id}/hint")
  public String getHint(@PathParam("id") Long id, HintRequestDTO request) {
    Exercise exercise = exerciseRepository.findById(id)
      .orElseThrow(() -> new NotFoundException("Exercise not found"));

    return llmService.generateHint(
      exercise.getDescription(),
      request.studentCode(),
      request.failingTestCode(),
      request.errorMessage()
    );
  }

  @Transactional(value = Transactional.TxType.REQUIRES_NEW)
  public Response saveExerciseWithTransaction(Long teacherId, LLMGenerationResultDTO result) {
    var creator = userRepository.findById(teacherId).orElseThrow();
    var newExercise = new Exercise(
      result.title(), result.description(), Difficulty.valueOf(result.difficulty()),
      Language.valueOf(result.language()), result.functionSignature(), result.solutionCode(), creator
    );

    for (String cName : result.concepts()) {
      String safeName = cName.trim();
      if(safeName.isBlank()) continue;
      Concept c = conceptRepository.findByName(safeName)
        .orElseGet(() -> conceptRepository.save(new Concept(safeName)));
      newExercise.addConcept(c);
    }

    var saved = exerciseRepository.save(newExercise);
    int order = 1;
    for (var tc : result.testCases()) {
      testCaseRepository.save(new TestCase(tc.junitCode(), order++, tc.visible(), saved));
    }
    return Response.status(Response.Status.CREATED).entity(saved).build();
  }

  @POST
  @Path("/{id}/refine")
  @Transactional
  @Operation(summary = "Raffiner une partie de l'exercice")
  public Response refineExercise(@PathParam("id") Long id, @RequestBody RefineRequestDTO dto) {
    try {
      // 1. On récupère d'abord l'exercice pour le contexte (Signature, Description...)
      Exercise ex = exerciseRepository.findById(id)
        .orElseThrow(() -> new NotFoundException("Exercice introuvable"));

      String result = null;

      switch (dto.targetType()) {
        case "TITLE" -> {
          result = llmService.refineTitle(ex.getTitle(), dto.instruction());
          // Mise à jour en base
          ex.updateContent(result, ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
          exerciseRepository.save(ex);
        }
        case "DESCRIPTION" -> {
          result = llmService.refineDescription(ex.getDescription(), dto.instruction());
          ex.updateContent(ex.getTitle(), result, ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), ex.getSolutionCode());
          exerciseRepository.save(ex);
        }
        case "SIGNATURE" -> {
          result = llmService.refineSignature(ex.getFunctionSignature(), dto.instruction());
          ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), result, ex.getSolutionCode());
          exerciseRepository.save(ex);
        }
        case "SOLUTION" -> {
          // Ici aussi, on peut utiliser currentContent si on veut supporter l'édition sans sauvegarde préalable
          String currentCode = (dto.currentContent() != null && !dto.currentContent().isBlank())
            ? dto.currentContent()
            : ex.getSolutionCode();

          result = llmService.refineSolution(currentCode, ex.getFunctionSignature(), dto.instruction());
          ex.updateContent(ex.getTitle(), ex.getDescription(), ex.getDifficulty(), ex.getLanguage(), ex.getFunctionSignature(), result);
          exerciseRepository.save(ex);
        }
        case "TEST" -> {
          String codeToRefine;
          boolean isNewTest = false;

          // --- LOGIQUE HYBRIDE ---
          // 1. Priorité au contenu envoyé par le front (pour les nouveaux tests non sauvegardés)
          if (dto.currentContent() != null && !dto.currentContent().isBlank()) {
            codeToRefine = dto.currentContent();
            // On considère que c'est un nouveau test si l'ID est null ou négatif (si tu gères les ids négatifs en front)
            if (dto.targetId() == null || dto.targetId() <= 0) {
              isNewTest = true;
            }
          }
          // 2. Sinon, on cherche en base de données
          else {
            if (dto.targetId() == null) return Response.status(400).entity("ID test requis").build();
            var tc = testCaseRepository.findById(dto.targetId())
              .orElseThrow(() -> new NotFoundException("Test introuvable"));
            codeToRefine = tc.getJunitCode();
          }

          // Contexte pour l'IA (On prend les autres tests pour l'exemple, facultatif mais aide la cohérence)
          String context = ex.getDescription();

          // Appel LLM
          result = llmService.refineTest(
            codeToRefine,
            context,
            ex.getFunctionSignature(),
            ex.getDescription(),
            dto.instruction()
          );

          // IMPORTANT : On ne sauvegarde en base QUE si le test existait déjà.
          // Pour les nouveaux tests, on renvoie juste le texte, le front fera le SAVE global plus tard.
          if (!isNewTest && dto.targetId() != null) {
            testCaseRepository.updateJunitCode(dto.targetId(), result);
          }
        }
      }

      ObjectNode jsonRes = mapper.createObjectNode();
      jsonRes.put("result", result);
      return Response.ok(jsonRes).build();

    } catch (Exception e) {
      e.printStackTrace(); // Utile pour voir l'erreur dans les logs quarkus
      return Response.status(500).entity("{\"message\":\"" + e.getMessage() + "\"}").build();
    }
  }

  @GET
  public Response getAllExercises() {
    return Response.ok(exerciseRepository.findAll()).build();
  }
  @GET
  @Path("/{id}")
  public Response getById(@PathParam("id") Long id) {
    return exerciseRepository.findById(id).map(e -> Response.ok(e).build()).orElse(Response.status(404).build());
  }

  @GET @Path("/teacher/{teacherId}")
  public Response getTeacherExercises(@PathParam("teacherId") Long teacherId) {
    List<Exercise> exercises = exerciseRepository.findAll().stream()
      .filter(ex -> ex.getCreatedBy() != null && java.util.Objects.equals(ex.getCreatedBy().getId(), teacherId))
      .collect(Collectors.toList());
    return Response.ok(exercises).build();
  }

  @PUT @Path("/{id}") @Transactional
  public Response updateExercise(@PathParam("id") Long id, UpdateExerciseDTO dto) {
    Exercise exercise = exerciseRepository.findById(id).orElseThrow(() -> new NotFoundException("Exercice non trouvé"));
    exercise.updateContent(dto.title(), dto.description(), dto.difficulty(), dto.language(), dto.functionSignature(), dto.solutionCode());
    exercise.setPublished(dto.published());
    exercise.clearConcepts();
    for (String cName : dto.concepts()) {
      if (cName.isBlank()) continue;
      Concept c = conceptRepository.findByName(cName).orElseGet(() -> conceptRepository.save(new Concept(cName)));
      exercise.addConcept(c);
    }
    exercise.clearTestCases();
    int order = 1;
    for (var tcDto : dto.testCases()) {
      testCaseRepository.save(new TestCase(tcDto.junitCode(), order++, tcDto.visible(), exercise));
    }
    return Response.ok(exercise).build();
  }

  @DELETE @Path("/{id}") @Transactional
  public Response deleteExercise(@PathParam("id") Long id) {
    exerciseRepository.delete(id);
    return Response.noContent().build();
  }
}