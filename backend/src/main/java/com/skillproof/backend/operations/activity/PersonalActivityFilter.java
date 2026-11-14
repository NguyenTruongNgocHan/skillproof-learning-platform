package com.skillproof.backend.operations.activity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Records authenticated API access metadata for personal activity and operational audit.
 * Request bodies, query strings, cookies, credentials and response bodies are never captured.
 */
@Component
public class PersonalActivityFilter extends OncePerRequestFilter {
  private final JdbcTemplate jdbc;

  public PersonalActivityFilter(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return !path.startsWith("/api/v1/")
        || path.startsWith("/api/v1/public/")
        || path.startsWith("/api/v1/analytics/events")
        || path.startsWith("/api/v1/recommendations")
        || path.startsWith("/api/v1/realtime/")
        || path.contains("/learning-sessions")
        || path.startsWith("/api/v1/payments/vnpay/")
        || path.startsWith("/api/v1/payments/zalopay/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws ServletException, IOException {
    try {
      chain.doFilter(request, response);
    } finally {
      Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
      if (authentication != null && authentication.isAuthenticated()
          && authentication.getPrincipal() instanceof UUID actor) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String category = isRead(method) ? "READ" : "ACTION";
        String role = authentication.getAuthorities().stream()
            .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
            .filter(a -> a.equals("ADMIN") || a.equals("ORGANIZER") || a.equals("LEARNER"))
            .findFirst().orElse("UNKNOWN");
        String outcome = response.getStatus() < 400 ? "SUCCESS" : "FAILURE";
        try {
          jdbc.update("""
              INSERT INTO personal_activity_event(
                  id, actor_id, actor_role, event_type, http_method, route, outcome,
                  http_status, occurred_at)
              VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
              """, UUID.randomUUID(), actor, role, category, method, routeTemplate(path),
              outcome, response.getStatus(), Instant.now());
        } catch (RuntimeException ignored) {
          // Activity logging must not change the result of the user's request.
        }
      }
    }
  }

  private static boolean isRead(String method) {
    return "GET".equals(method) || "HEAD".equals(method);
  }

  private static String routeTemplate(String path) {
    String[] parts = path.split("/");
    StringBuilder safe = new StringBuilder();
    for (String part : parts) {
      safe.append('/');
      if (part.isBlank()) continue;
      if (part.matches("[0-9a-fA-F]{8}-[0-9a-fA-F-]{27,36}") || part.matches("\\d+")) {
        safe.append("{id}");
      } else {
        safe.append(part.substring(0, Math.min(part.length(), 80)));
      }
    }
    return safe.substring(0, Math.min(safe.length(), 300));
  }
}
