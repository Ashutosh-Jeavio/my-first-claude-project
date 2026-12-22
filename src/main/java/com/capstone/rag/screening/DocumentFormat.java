package com.capstone.rag.screening;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** The formats ingestion accepts, with their extensions and the MIME types each must detect as. */
public enum DocumentFormat {
  PDF(List.of("pdf"), Set.of("application/pdf")),
  DOCX(
      List.of("docx"),
      Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document")),
  PPTX(
      List.of("pptx"),
      Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation")),
  HTML(List.of("html", "htm"), Set.of("text/html", "application/xhtml+xml"));

  private final List<String> extensions;
  private final Set<String> mimeTypes;

  DocumentFormat(List<String> extensions, Set<String> mimeTypes) {
    this.extensions = extensions;
    this.mimeTypes = mimeTypes;
  }

  public static Optional<DocumentFormat> fromFileName(String name) {
    String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    if (name.lastIndexOf('.') < 0) {
      return Optional.empty();
    }
    return Arrays.stream(values())
        .filter(format -> format.extensions.contains(extension))
        .findFirst();
  }

  public Set<String> mimeTypes() {
    return mimeTypes;
  }
}
