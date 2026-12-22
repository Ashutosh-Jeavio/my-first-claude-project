package com.capstone.rag.web;

import org.springframework.http.HttpStatus;

/** Every error the API returns, each with its status and a generic message (API-24). */
public enum ErrorCode {
  VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "The request is not valid."),
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "A valid API key is required."),
  NOT_FOUND(HttpStatus.NOT_FOUND, "Not found."),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "This method is not allowed."),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send application/json."),
  QUERY_REJECTED(HttpStatus.UNPROCESSABLE_ENTITY, "This question can't be processed."),
  RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again shortly."),
  UPSTREAM_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "A required service is unavailable."),
  ANSWER_WITHHELD(HttpStatus.BAD_GATEWAY, "The answer was withheld for safety."),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong.");

  private final HttpStatus status;
  private final String message;

  ErrorCode(HttpStatus status, String message) {
    this.status = status;
    this.message = message;
  }

  public HttpStatus status() {
    return status;
  }

  public String message() {
    return message;
  }
}
