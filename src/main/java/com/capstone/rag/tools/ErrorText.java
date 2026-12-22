package com.capstone.rag.tools;

import java.util.regex.Pattern;
import org.springframework.core.NestedExceptionUtils;

/** Makes an error message safe to print. */
final class ErrorText {

  private static final Pattern URL_CREDENTIALS = Pattern.compile("://[^/\\s:@]+:[^/\\s@]+@");
  private static final Pattern SECRET_VALUE =
      Pattern.compile("(?i)\\b(password|pwd|api-key|apikey|token)=[^&;\\s]+");
  private static final Pattern DATABASE_USER = Pattern.compile("(?i)\\buser \"[^\"]*\"");

  private ErrorText() {}

  static String redact(String message) {
    if (message == null) {
      return "unknown error";
    }
    String redacted = URL_CREDENTIALS.matcher(message).replaceAll("://***@");
    redacted = SECRET_VALUE.matcher(redacted).replaceAll("$1=***");
    return DATABASE_USER.matcher(redacted).replaceAll("user \"***\"");
  }

  /** The redacted message of the deepest cause, which for a database is the driver's reason. */
  static String reason(Throwable failure) {
    return redact(NestedExceptionUtils.getMostSpecificCause(failure).getMessage());
  }
}
