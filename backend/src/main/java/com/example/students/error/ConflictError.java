package com.example.students.error;

import java.util.List;

/** A duplicate or state conflict: HTTP 409. */
public class ConflictError extends AppError {

  public ConflictError(String code, String message, List<FieldIssue> details) {
    super(code, message, details);
  }
}
