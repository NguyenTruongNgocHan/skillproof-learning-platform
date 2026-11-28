package com.skillproof.backend.api;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Static guard against silently dropping a functional API area during backend refactors. */
class ApiControllerInventoryTest {
  private static final Path API_ROOT = Path.of("src/main/java/com/skillproof/backend");
  private static final Pattern MAPPING =
      Pattern.compile("@(RequestMapping|GetMapping|PostMapping|PutMapping|PatchMapping|DeleteMapping)");

  @Test
  void allCoreFunctionalAreasExposeControllersAndRoutes() throws Exception {
    List<Path> controllers;
    try (var paths = Files.walk(API_ROOT)) {
      controllers = paths.filter(p -> p.toString().endsWith("Controller.java")).toList();
    }
    String source = controllers.stream().map(ApiControllerInventoryTest::read).collect(Collectors.joining("\n"));
    long routeDeclarations = MAPPING.matcher(source).results().count();

    assertTrue(controllers.size() >= 50, "Expected controllers for the frozen functional modules");
    assertTrue(routeDeclarations >= 250, "Unexpectedly few route declarations: " + routeDeclarations);
    for (String required : List.of(
        "/api/v1/auth", "@PostMapping(\"/register\")", "/course-versions/{versionId}/outline", "/enroll",
        "/assignments/{assignmentId}/submissions", "/assessments/{id}/publish",
        "/question-contributions", "/payment-orders", "/admin/certification-programs",
        "/community/content", "/battles", "/media", "/discovery", "/organizations",
        "/library/resources", "/admin/analytics", "/research-data-requests",
        "/me/courses", "/courses/{courseId}/authoring", "@PutMapping(\"/courses/{courseId}\")",
        "@PostMapping(\"/courses/{courseId}/archive\")", "/course-versions/{versionId}/module-order",
        "/course-modules/{moduleId}/lesson-order", "/course-lessons/{lessonId}/resource-order",
        "/assignments/{assignmentId}/rubric/{criterionId}", "/lesson-quizzes/{quizId}/questions/{questionVersionId}",
        "/learning-history", "/assessment-attempts", "/lesson-quiz-attempts",
        "@GetMapping(\"/{credentialId}\")", "/payment-orders", "/payment-refunds",
        "/admin/security-audit-events", "/admin/reconciliation-events", "@PostMapping(\"/ticket\")",
        "/community/content/{id}/reviews", "/community/content/{id}/comments",
        "/courses/{courseId}/enrollments", "/suspend", "/me/question-contributions",
        "@GetMapping(\"/profile\")", "/admin/issuer-applications/{applicationId}/evidence")) {
      assertTrue(source.contains(required), "Missing expected API route declaration: " + required);
    }
  }

  private static String read(Path path) {
    try {
      return Files.readString(path);
    } catch (Exception exception) {
      throw new IllegalStateException("Could not read controller source " + path, exception);
    }
  }
}
