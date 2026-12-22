package com.capstone.rag.documentloader;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/** The file name shown with a citation. It reaches the model and the caller, so it is screened. */
final class DisplayName {

  private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}\\p{Cf}\\u2028\\u2029]");
  private static final Pattern WORD_SEPARATORS = Pattern.compile("[_.-]+");

  private DisplayName() {}

  /** The part of the connector-relative path after the last {@code /}. */
  static String fileName(String relativePath) {
    String name = relativePath.substring(relativePath.lastIndexOf('/') + 1);
    return CONTROL.matcher(name).replaceAll("");
  }

  /** The name as written and with its separators read as spaces, so both are scanned. */
  static List<String> scannedForms(String name) {
    return List.of(name, WORD_SEPARATORS.matcher(name).replaceAll(" "));
  }

  /** Redacts the name without its extension, so the extension isn't read as part of an address. */
  static String redacted(String name, UnaryOperator<String> redact) {
    int dot = name.lastIndexOf('.');
    return dot <= 0
        ? redact.apply(name)
        : redact.apply(name.substring(0, dot)) + name.substring(dot);
  }
}
