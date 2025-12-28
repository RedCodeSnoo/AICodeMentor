package fr.uge.aicodementor.service.generation;

@FunctionalInterface
public interface HintProvider {
  String generateHint(String description, String solutionCode, String studentCode, String failingTest, String error);
}