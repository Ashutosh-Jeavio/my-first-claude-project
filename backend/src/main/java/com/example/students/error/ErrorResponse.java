package com.example.students.error;

import com.example.students.web.ApiResponse;
import java.util.List;

/** The org error shape: {@code { "error": { code, message, details }, "meta": { requestId } }}. */
public record ErrorResponse(ErrorBody error, ApiResponse.Meta meta) {

  public record ErrorBody(String code, String message, List<FieldIssue> details) {}

  static ErrorResponse of(String code, String message, List<FieldIssue> details) {
    return new ErrorResponse(
        new ErrorBody(code, message, details),
        new ApiResponse.Meta(com.example.students.web.RequestIdFilter.currentRequestId()));
  }
}
