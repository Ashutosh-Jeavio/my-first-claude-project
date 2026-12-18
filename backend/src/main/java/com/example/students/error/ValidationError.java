package com.example.students.error;

import java.util.List;

/** Bad input from the client: HTTP 400. */
public class ValidationError extends AppError {

  public static final String CODE = "VALIDATION_ERROR";

  public ValidationError(String message, List<FieldIssue> details) {
    super(CODE, message, details);
  }
}
