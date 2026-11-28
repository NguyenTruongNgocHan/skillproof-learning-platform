package com.skillproof.backend.freeze;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

/** Runtime route-registration smoke test. Enable after PostgreSQL/Flyway are running. */
@EnabledIfEnvironmentVariable(named = "POSTGRES_IT_ENABLED", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "springdoc.api-docs.enabled=true")
@ActiveProfiles({"test", "postgres-test"})
class ApiContractIntegrationTest {
  @Value("${local.server.port}") int port;
  @Autowired com.fasterxml.jackson.databind.ObjectMapper jackson2ObjectMapper;

  @Test
  void applicationPublishesCoreRoutesForAllMajorWorkflows() throws Exception {
    assertThat(jackson2ObjectMapper).isNotNull();
    var swagger = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/swagger-ui.html")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(swagger.statusCode()).isIn(200, 301, 302, 307, 308);

    var response = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/v3/api-docs")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    var paths = new ObjectMapper().readTree(response.body()).path("paths");
    for (String path : new String[] {
        "/api/v1/auth/register",
        "/api/v1/courses",
        "/api/v1/me/courses",
        "/api/v1/courses/{courseId}",
        "/api/v1/courses/{courseId}/archive",
        "/api/v1/courses/{courseId}/authoring",
        "/api/v1/course-versions/{versionId}/module-order",
        "/api/v1/course-modules/{moduleId}/lesson-order",
        "/api/v1/course-lessons/{lessonId}/resource-order",
        "/api/v1/assignments/{assignmentId}",
        "/api/v1/assignments/{assignmentId}/rubric/{criterionId}",
        "/api/v1/lesson-quizzes/{quizId}",
        "/api/v1/lesson-quizzes/{quizId}/questions/{questionVersionId}",
        "/api/v1/course-versions/{versionId}/outline",
        "/api/v1/me/enrollments/{enrollmentId}/learning-history",
        "/api/v1/me/enrollments/{enrollmentId}/assessment-attempts",
        "/api/v1/me/enrollments/{enrollmentId}/lesson-quiz-attempts",
        "/api/v1/course-versions/{versionId}/assessments",
        "/api/v1/assignments/{assignmentId}/submissions",
        "/api/v1/question-contributions",
        "/api/v1/course-versions/{versionId}/payment-orders",
        "/api/v1/admin/certification-programs",
        "/api/v1/public/certificates/{credentialId}",
        "/api/v1/community/content",
        "/api/v1/community/content/{id}",
        "/api/v1/community/content/{id}/reviews",
        "/api/v1/community/content/{id}/comments",
        "/api/v1/me/payment-orders",
        "/api/v1/me/payment-refunds",
        "/api/v1/me/payment-transactions/{transactionId}/refunds",
        "/api/v1/admin/security-audit-events",
        "/api/v1/admin/reconciliation-events",
        "/api/v1/realtime/ticket",
        "/api/v1/battles/queue",
        "/api/v1/media/upload-tickets",
        "/api/v1/discovery/recommendations",
        "/api/v1/organizations",
        "/api/v1/library/resources",
        "/api/v1/admin/analytics/overview",
        "/api/v1/admin/research-data-requests"
    }) {
      assertThat(paths.has(path)).as("OpenAPI route %s", path).isTrue();
    }
  }
}
