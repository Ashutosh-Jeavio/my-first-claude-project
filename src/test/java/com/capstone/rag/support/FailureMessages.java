package com.capstone.rag.support;

import java.util.Locale;

/** Assertions on binding failures that don't depend on how Boot spells a property name. */
public final class FailureMessages {

  private FailureMessages() {}

  public static boolean mentionsProperty(Throwable failure, String property) {
    Throwable root = failure;
    while (root.getCause() != null) {
      root = root.getCause();
    }
    return normalize(root.getMessage()).contains(normalize(property));
  }

  private static String normalize(String text) {
    return text.replace("-", "").toLowerCase(Locale.ROOT);
  }
}
