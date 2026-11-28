package com.skillproof.backend.common.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class JsonSecurityExceptionHandler implements AuthenticationEntryPoint, AccessDeniedHandler {
  private final ObjectMapper mapper;
  public JsonSecurityExceptionHandler(ObjectMapper mapper) { this.mapper = mapper; }

  @Override
  public void commence(HttpServletRequest request, HttpServletResponse response,
      org.springframework.security.core.AuthenticationException exception) throws IOException {
    write(response, 401, "UNAUTHORIZED", "Authentication is required", request.getRequestURI());
  }

  @Override
  public void handle(HttpServletRequest request, HttpServletResponse response,
      AccessDeniedException exception) throws IOException {
    write(response, 403, "FORBIDDEN", "You do not have permission to perform this action", request.getRequestURI());
  }

  private void write(HttpServletResponse response, int status, String code,
      String message, String path) throws IOException {
    response.setStatus(status);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    mapper.writeValue(response.getOutputStream(),
        new ApiError(Instant.now(), status, code, message, path, Map.of()));
  }
}
