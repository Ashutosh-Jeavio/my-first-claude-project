package com.example.students.error;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/** The only place that turns an exception into a response. Always the org error envelope. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  static final String EMAIL_CONSTRAINT = "uq_students_email";
  static final String EMAIL_TAKEN = "EMAIL_ALREADY_EXISTS";
  static final String EMAIL_TAKEN_MESSAGE = "A student with this email already exists";
  private static final String VALIDATION_MESSAGE = "The request is not valid";
  private static final String INTERNAL_MESSAGE = "Something went wrong. Please try again.";

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldIssue> details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(error -> new FieldIssue(error.getField(), error.getDefaultMessage()))
            .toList();
    return respond(
        HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", VALIDATION_MESSAGE, details, headers);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return respond(
        HttpStatus.BAD_REQUEST,
        "VALIDATION_ERROR",
        VALIDATION_MESSAGE,
        unreadableBodyDetails(ex),
        headers);
  }

  /**
   * Any other framework-raised error (404, 405, 415, missing parameter, ...) keeps the envelope.
   */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpStatus status = HttpStatus.valueOf(statusCode.value());
    String message = status.is5xxServerError() ? INTERNAL_MESSAGE : status.getReasonPhrase();
    return respond(
        status,
        codeFor(status),
        message,
        List.of(),
        headers,
        status.is5xxServerError() ? ex : null);
  }

  @ExceptionHandler(AppError.class)
  ResponseEntity<Object> handleAppError(AppError ex) {
    HttpStatus status = ex instanceof ConflictError ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
    return respond(status, ex.code(), ex.getMessage(), ex.details(), HttpHeaders.EMPTY);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex) {
    if (namesEmailConstraint(ex)) {
      return respond(
          HttpStatus.CONFLICT,
          EMAIL_TAKEN,
          EMAIL_TAKEN_MESSAGE,
          List.of(new FieldIssue("email", EMAIL_TAKEN_MESSAGE)),
          HttpHeaders.EMPTY);
    }
    return internalError(ex);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> handleUnexpected(Exception ex) {
    return internalError(ex);
  }

  private ResponseEntity<Object> internalError(Exception ex) {
    return respond(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "INTERNAL_ERROR",
        INTERNAL_MESSAGE,
        List.of(),
        HttpHeaders.EMPTY,
        ex);
  }

  private static boolean namesEmailConstraint(DataIntegrityViolationException ex) {
    Throwable root = NestedExceptionUtils.getMostSpecificCause(ex);
    String message = root.getMessage();
    return message != null && message.toLowerCase().contains(EMAIL_CONSTRAINT);
  }

  private static List<FieldIssue> unreadableBodyDetails(HttpMessageNotReadableException ex) {
    for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof JacksonException jackson) {
        String field = lastPropertyName(jackson);
        if (field == null) {
          return List.of();
        }
        boolean unknown = jackson instanceof UnrecognizedPropertyException;
        return List.of(new FieldIssue(field, unknown ? "Unknown field" : "Invalid value"));
      }
    }
    return List.of();
  }

  private static String lastPropertyName(JacksonException exception) {
    String name = null;
    for (JacksonException.Reference reference : exception.getPath()) {
      if (reference.getPropertyName() != null) {
        name = reference.getPropertyName();
      }
    }
    return name;
  }

  private static String codeFor(HttpStatus status) {
    return switch (status) {
      case BAD_REQUEST -> "VALIDATION_ERROR";
      case NOT_FOUND -> "NOT_FOUND";
      case METHOD_NOT_ALLOWED -> "METHOD_NOT_ALLOWED";
      case NOT_ACCEPTABLE -> "NOT_ACCEPTABLE";
      case UNSUPPORTED_MEDIA_TYPE -> "UNSUPPORTED_MEDIA_TYPE";
      default -> status.is5xxServerError() ? "INTERNAL_ERROR" : "BAD_REQUEST";
    };
  }

  private ResponseEntity<Object> respond(
      HttpStatus status,
      String code,
      String message,
      List<FieldIssue> details,
      HttpHeaders headers) {
    return respond(status, code, message, details, headers, null);
  }

  private ResponseEntity<Object> respond(
      HttpStatus status,
      String code,
      String message,
      List<FieldIssue> details,
      HttpHeaders headers,
      Exception cause) {
    logOutcome(status, code, details, cause);
    HttpHeaders responseHeaders = new HttpHeaders();
    responseHeaders.putAll(headers);
    responseHeaders.setContentType(MediaType.APPLICATION_JSON);
    return new ResponseEntity<>(ErrorResponse.of(code, message, details), responseHeaders, status);
  }

  /** 4xx: code and field names only. 5xx: the exception. Never the request body or any value. */
  private void logOutcome(
      HttpStatus status, String code, List<FieldIssue> details, Exception cause) {
    if (status.is5xxServerError()) {
      log.atError().addKeyValue("code", code).setCause(cause).log("Request failed");
      return;
    }
    log.atWarn()
        .addKeyValue("code", code)
        .addKeyValue("fields", details.stream().map(FieldIssue::field).toList())
        .log("Request rejected");
  }
}
