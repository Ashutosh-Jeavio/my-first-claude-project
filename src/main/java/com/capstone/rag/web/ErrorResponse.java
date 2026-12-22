package com.capstone.rag.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.slf4j.MDC;

/** The org error envelope. */
public record ErrorResponse(Error error, ResponseMeta meta) {

  public record Error(
      String code,
      String message,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldIssue> details) {}

  /** What is wrong with one field; the rejected value is never included. */
  public record FieldIssue(String field, String issue) {}

  public static ErrorResponse of(ErrorCode code, List<FieldIssue> details) {
    return new ErrorResponse(
        new Error(code.name(), code.message(), details),
        new ResponseMeta(MDC.get(RequestIdFilter.MDC_KEY), List.of()));
  }
}
