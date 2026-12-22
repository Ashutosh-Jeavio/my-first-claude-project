package com.capstone.rag.web;

import com.capstone.rag.embedding.VoyageEmbeddingException;
import com.capstone.rag.generation.AnswerWithheldException;
import com.capstone.rag.generation.GenerationFailedException;
import com.capstone.rag.queryembedding.InjectionDetectedException;
import com.capstone.rag.queryembedding.InvalidQueryException;
import com.capstone.rag.retrieval.RateLimitExceededException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into the org error envelope (SPRING-06). Messages are generic; 4xx logs name
 * the exception class only, because exception messages can quote the request body.
 */
@RestControllerAdvice
public class ApiErrorAdvice extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(ApiErrorAdvice.class);

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException failure,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<ErrorResponse.FieldIssue> details =
        failure.getBindingResult().getFieldErrors().stream()
            .map(error -> new ErrorResponse.FieldIssue(error.getField(), error.getDefaultMessage()))
            .toList();
    warn(failure, ErrorCode.VALIDATION_ERROR);
    return body(ErrorCode.VALIDATION_ERROR, status, headers, details);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception failure,
      Object body,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ErrorCode code = codeFor(status);
    if (status.is5xxServerError()) {
      LOG.error("request_failed code={}", code, failure);
    } else {
      warn(failure, code);
    }
    return body(code, status, headers, List.of());
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<Object> unauthenticated(AuthenticationException failure) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    warn(failure, ErrorCode.UNAUTHENTICATED);
    return body(ErrorCode.UNAUTHENTICATED, HttpStatus.UNAUTHORIZED, headers, List.of());
  }

  @ExceptionHandler(InvalidQueryException.class)
  ResponseEntity<Object> invalidQuestion(InvalidQueryException failure) {
    String issue =
        failure.reason() == InvalidQueryException.Reason.BLANK
            ? "must not be blank"
            : "must be at most 256 tokens";
    warn(failure, ErrorCode.VALIDATION_ERROR);
    return body(
        ErrorCode.VALIDATION_ERROR,
        HttpStatus.BAD_REQUEST,
        new HttpHeaders(),
        List.of(new ErrorResponse.FieldIssue("question", issue)));
  }

  @ExceptionHandler(InjectionDetectedException.class)
  ResponseEntity<Object> rejectedQuestion(InjectionDetectedException failure) {
    warn(failure, ErrorCode.QUERY_REJECTED);
    return body(
        ErrorCode.QUERY_REJECTED, ErrorCode.QUERY_REJECTED.status(), new HttpHeaders(), List.of());
  }

  @ExceptionHandler(RateLimitExceededException.class)
  ResponseEntity<Object> rateLimited(RateLimitExceededException failure) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(failure.retryAfterSeconds()));
    warn(failure, ErrorCode.RATE_LIMITED);
    return body(ErrorCode.RATE_LIMITED, HttpStatus.TOO_MANY_REQUESTS, headers, List.of());
  }

  @ExceptionHandler({VoyageEmbeddingException.class, GenerationFailedException.class})
  ResponseEntity<Object> upstreamFailure(RuntimeException failure) {
    return serverError(ErrorCode.UPSTREAM_UNAVAILABLE, failure);
  }

  @ExceptionHandler(AnswerWithheldException.class)
  ResponseEntity<Object> withheld(AnswerWithheldException failure) {
    return serverError(ErrorCode.ANSWER_WITHHELD, failure);
  }

  @ExceptionHandler({DataAccessException.class, TransactionException.class})
  ResponseEntity<Object> databaseFailure(RuntimeException failure) {
    // A database message quotes the SQL, which holds the caller's tenant and roles (DATA-33).
    LOG.error("request_failed code={}", ErrorCode.INTERNAL_ERROR, withoutMessages(failure));
    return body(
        ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.status(), new HttpHeaders(), List.of());
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> unexpected(Exception failure) {
    return serverError(ErrorCode.INTERNAL_ERROR, failure);
  }

  private static ResponseEntity<Object> serverError(ErrorCode code, Exception failure) {
    LOG.error("request_failed code={}", code, failure);
    return body(code, code.status(), new HttpHeaders(), List.of());
  }

  /** The same types and stack traces, with no message anywhere in the chain. */
  private static Throwable withoutMessages(Throwable failure) {
    if (failure == null) {
      return null;
    }
    Throwable copy =
        new Throwable(failure.getClass().getName(), withoutMessages(failure.getCause()));
    copy.setStackTrace(failure.getStackTrace());
    return copy;
  }

  private static void warn(Exception failure, ErrorCode code) {
    LOG.warn("request_refused code={} error={}", code, failure.getClass().getSimpleName());
  }

  private static ErrorCode codeFor(HttpStatusCode status) {
    if (status.is5xxServerError()) {
      return ErrorCode.INTERNAL_ERROR;
    }
    return switch (status.value()) {
      case 404 -> ErrorCode.NOT_FOUND;
      case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
      case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
      default -> ErrorCode.VALIDATION_ERROR;
    };
  }

  private static ResponseEntity<Object> body(
      ErrorCode code,
      HttpStatusCode status,
      HttpHeaders headers,
      List<ErrorResponse.FieldIssue> details) {
    return ResponseEntity.status(status)
        .headers(headers)
        .contentType(MediaType.APPLICATION_JSON)
        .body(ErrorResponse.of(code, details));
  }
}
