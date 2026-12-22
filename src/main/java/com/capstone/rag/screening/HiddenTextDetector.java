package com.capstone.rag.screening;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Finds hidden and zero-width text in every ingested format (RAG-08). */
@Component
public class HiddenTextDetector {

  private static final Pattern ZERO_WIDTH = Pattern.compile("[\u200B\u200C\uFEFF]");

  private final List<FormatInspector> inspectors =
      List.of(
          new HtmlHiddenTextDetector(),
          new PdfHiddenTextDetector(),
          new DocxHiddenTextDetector(),
          new PptxHiddenTextDetector());

  public static boolean containsZeroWidth(String text) {
    return ZERO_WIDTH.matcher(text).find();
  }

  public HiddenTextResult detect(byte[] content, DocumentFormat format) {
    FormatInspector.Findings findings = inspect(content, format);
    Set<String> kinds = new TreeSet<>(findings.kinds());
    String hidden = findings.hiddenText();
    if (containsZeroWidth(findings.allText())) {
      kinds.add("zero_width");
    }
    return new HiddenTextResult(Set.copyOf(kinds), hidden, findings.metadataLayerText());
  }

  private FormatInspector.Findings inspect(byte[] content, DocumentFormat format) {
    FormatInspector inspector =
        inspectors.stream().filter(one -> one.format() == format).findFirst().orElseThrow();
    try {
      return inspector.inspect(content);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}
