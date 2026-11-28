package com.skillproof.backend.common.api;

import com.skillproof.backend.common.domain.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<ApiError> business(BusinessException exception, HttpServletRequest request) {
    return ResponseEntity.status(exception.status()).body(new ApiError(
        Instant.now(), exception.status().value(), exception.code(), exception.getMessage(),
        request.getRequestURI(), Map.of()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> invalid(MethodArgumentNotValidException exception, HttpServletRequest request) {
    var fields = exception.getBindingResult().getFieldErrors().stream().collect(
        Collectors.toMap(error -> error.getField(),
            error -> error.getDefaultMessage() == null ? "Invalid value" : error.getDefaultMessage(),
            (first, ignored) -> first));
    return ResponseEntity.badRequest().body(new ApiError(
        Instant.now(), 400, "VALIDATION_ERROR", "Request validation failed", request.getRequestURI(), fields));
  }

  @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
  ResponseEntity<ApiError> invalidRequest(Exception exception, HttpServletRequest request) {
    return ResponseEntity.badRequest().body(new ApiError(
        Instant.now(), 400, "INVALID_REQUEST", "Request data is invalid", request.getRequestURI(), Map.of()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<ApiError> badArgument(IllegalArgumentException exception, HttpServletRequest request) {
    return ResponseEntity.badRequest().body(new ApiError(Instant.now(),400,"INVALID_REQUEST",exception.getMessage()==null?"Request data is invalid":exception.getMessage(),request.getRequestURI(),Map.of()));
  }

  @ExceptionHandler(org.springframework.dao.EmptyResultDataAccessException.class)
  ResponseEntity<ApiError> notFound(org.springframework.dao.EmptyResultDataAccessException exception, HttpServletRequest request) {
    return ResponseEntity.status(404).body(new ApiError(Instant.now(),404,"RESOURCE_NOT_FOUND","Requested resource was not found",request.getRequestURI(),Map.of()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiError> conflict(DataIntegrityViolationException exception, HttpServletRequest request) {
    return ResponseEntity.status(409).body(new ApiError(
        Instant.now(), 409, "RESOURCE_CONFLICT", "The request conflicts with stored data",
        request.getRequestURI(), Map.of()));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unknown(Exception exception, HttpServletRequest request) {
    log.error("Unhandled request failure at {}", request.getRequestURI(), exception);
    return ResponseEntity.internalServerError().body(new ApiError(
        Instant.now(), 500, "INTERNAL_ERROR", "Unexpected server error", request.getRequestURI(), Map.of()));
  }
}
