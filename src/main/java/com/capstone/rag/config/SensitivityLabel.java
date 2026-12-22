package com.capstone.rag.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** How sensitive a document is. Declaration order is the sensitivity order, lowest first. */
public enum SensitivityLabel {
  PUBLIC,
  INTERNAL,
  CONFIDENTIAL,
  RESTRICTED;

  public String value() {
    return name().toLowerCase(Locale.ROOT);
  }

  public static Optional<SensitivityLabel> fromValue(String value) {
    return Arrays.stream(values()).filter(label -> label.value().equals(value)).findFirst();
  }
}
