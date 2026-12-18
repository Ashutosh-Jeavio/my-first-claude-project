package com.example.students.error;

import java.util.List;

/** Base of the org error hierarchy. The handler maps each subtype to an HTTP status. */
public abstract class AppError extends RuntimeException {

  private final String code;
  private final transient List<FieldIssue> details;

  protected AppError(String code, String message, List<FieldIssue> details) {
    super(message);
    this.code = code;
    this.details = List.copyOf(details);
  }

  public String code() {
    return code;
  }

  public List<FieldIssue> details() {
    return details;
  }
}
