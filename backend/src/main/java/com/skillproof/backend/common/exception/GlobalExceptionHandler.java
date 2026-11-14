package com.skillproof.backend.common.exception;

import com.skillproof.backend.media.application.exception.StorageException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(org.springframework.dao.EmptyResultDataAccessException.class)
  public ResponseEntity<ApiError> missingRow(Exception e, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ApiError.of(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                "Resource unavailable",
                request.getRequestURI()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleValidation(
      MethodArgumentNotValidException exception, HttpServletRequest request) {

    Map<String, String> fieldErrors = new LinkedHashMap<>();

    exception
        .getBindingResult()
        .getFieldErrors()
        .forEach(error -> fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));

    ApiError error =
        ApiError.validation(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_ERROR",
            "The request contains invalid fields.",
            request.getRequestURI(),
            fieldErrors);

    return ResponseEntity.badRequest().body(error);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ApiError> handleConstraintViolation(
      ConstraintViolationException exception, HttpServletRequest request) {

    ApiError error =
        ApiError.of(
            HttpStatus.BAD_REQUEST,
            "CONSTRAINT_VIOLATION",
            "The request violates a constraint.",
            request.getRequestURI());

    return ResponseEntity.badRequest().body(error);
  }

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<ApiError> handleBadRequest(
      BadRequestException exception, HttpServletRequest request) {

    ApiError error =
        ApiError.of(
            HttpStatus.BAD_REQUEST,
            exception.getCode(),
            exception.getMessage(),
            request.getRequestURI());

    return ResponseEntity.badRequest().body(error);
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ApiError> handleConflict(
      ConflictException exception, HttpServletRequest request) {

    ApiError error =
        ApiError.of(
            HttpStatus.CONFLICT,
            exception.getCode(),
            exception.getMessage(),
            request.getRequestURI());

    return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
  }

  @ExceptionHandler(UnauthorizedException.class)
  public ResponseEntity<ApiError> handleUnauthorized(
      UnauthorizedException exception, HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(
            ApiError.of(
                HttpStatus.UNAUTHORIZED,
                exception.getCode(),
                exception.getMessage(),
                request.getRequestURI()));
  }

  @ExceptionHandler(NotFoundException.class)
  public ResponseEntity<ApiError> handleNotFound(
      NotFoundException exception, HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ApiError.of(
                HttpStatus.NOT_FOUND,
                exception.getCode(),
                exception.getMessage(),
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
  public ResponseEntity<ApiError> handleForbidden(
      org.springframework.security.access.AccessDeniedException exception,
      HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(
            ApiError.of(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to perform this action.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
  public ResponseEntity<ApiError> handleDataConflict(
      org.springframework.dao.DataIntegrityViolationException exception,
      HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                HttpStatus.CONFLICT,
                "DATA_CONFLICT",
                "This change conflicts with existing content or a database constraint.",
                request.getRequestURI()));
  }

  @ExceptionHandler(StorageException.class)
  public ResponseEntity<ApiError> handleStorage(
      StorageException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(
            ApiError.of(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.code(),
                exception.getMessage(),
                request.getRequestURI()));
  }

  @ExceptionHandler({
    org.springframework.http.converter.HttpMessageNotReadableException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
    org.springframework.web.bind.MissingServletRequestParameterException.class,
    org.springframework.web.bind.MissingRequestHeaderException.class,
    org.springframework.web.multipart.support.MissingServletRequestPartException.class
  })
  public ResponseEntity<ApiError> handleMalformedRequest(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                HttpStatus.BAD_REQUEST,
                "REQUEST_INVALID",
                "Malformed request or invalid parameter.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiError> handleUploadSize(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(
            ApiError.of(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "MEDIA_SIZE",
                "Upload exceeds the configured limit.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ApiError> handleMethod(Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .body(
            ApiError.of(
                HttpStatus.METHOD_NOT_ALLOWED,
                "METHOD_NOT_ALLOWED",
                "HTTP method is not supported.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ApiError> handleContentType(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(
            ApiError.of(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "CONTENT_TYPE_INVALID",
                "Content type is not supported.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
  public ResponseEntity<ApiError> handleMissingRoute(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ApiError.of(
                HttpStatus.NOT_FOUND,
                "ROUTE_NOT_FOUND",
                "Route not found.",
                request.getRequestURI()));
  }

  @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
  public ResponseEntity<ApiError> handleStatus(
      org.springframework.web.server.ResponseStatusException exception,
      HttpServletRequest request) {
    var status = HttpStatus.valueOf(exception.getStatusCode().value());
    return ResponseEntity.status(status)
        .body(
            ApiError.of(
                status,
                status.name(),
                exception.getReason() == null ? status.getReasonPhrase() : exception.getReason(),
                request.getRequestURI()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ApiError> handleArgument(
      IllegalArgumentException exception, HttpServletRequest request) {
    return ResponseEntity.badRequest()
        .body(
            ApiError.of(
                HttpStatus.BAD_REQUEST,
                "REQUEST_INVALID",
                "Invalid request value.",
                request.getRequestURI()));
  }

  @ExceptionHandler(java.util.NoSuchElementException.class)
  public ResponseEntity<ApiError> handleMissing(
      java.util.NoSuchElementException exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ApiError.of(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                "Resource not found.",
                request.getRequestURI()));
  }

  @ExceptionHandler({
    org.springframework.dao.PessimisticLockingFailureException.class,
    org.springframework.dao.OptimisticLockingFailureException.class
  })
  public ResponseEntity<ApiError> handleConcurrentChange(
      Exception exception, HttpServletRequest request) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(
            ApiError.of(
                HttpStatus.CONFLICT,
                "CONCURRENT_MODIFICATION",
                "The record changed concurrently. Reload and retry.",
                request.getRequestURI()));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleUnexpected(
      Exception exception, HttpServletRequest request) {

    log.error(
        "Unhandled exception for {} {}", request.getMethod(), request.getRequestURI(), exception);

    ApiError error =
        ApiError.of(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_ERROR",
            "An unexpected error occurred.",
            request.getRequestURI());

    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
  }
}
