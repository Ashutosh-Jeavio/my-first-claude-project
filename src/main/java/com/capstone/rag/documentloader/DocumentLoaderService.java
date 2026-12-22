package com.capstone.rag.documentloader;

import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.screening.DocumentFormat;
import com.capstone.rag.screening.DocumentQuarantinedException;
import com.capstone.rag.screening.HiddenTextDetector;
import com.capstone.rag.screening.HiddenTextResult;
import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.OffsetRedaction;
import com.capstone.rag.screening.ScanResult;
import com.capstone.rag.screening.SensitiveDataRedactor;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/** Checks, extracts, screens and redacts one file, in the order the design fixes. */
@Component
public class DocumentLoaderService implements DocumentLoader {

  private static final Pattern CONTROL_OR_REPLACEMENT =
      Pattern.compile("[\\p{Cc}&&[^\\n\\t]]|\uFFFD");
  private static final List<String> RULES_CHECKED =
      List.of("RAG-01", "RAG-02", "RAG-03", "RAG-04", "RAG-07", "RAG-08", "DATA-13");

  /** The bytes under test, with what is already known about them. */
  private record Candidate(byte[] content, String hash, DocumentFormat format) {}

  private final SourceLocator locator;
  private final IngestionProperties properties;
  private final HiddenTextDetector hiddenTextDetector;
  private final InjectionScanner scanner;
  private final SensitiveDataRedactor redactor;
  private final TikaExtraction tika = new TikaExtraction();

  public DocumentLoaderService(
      SourceLocator locator,
      IngestionProperties properties,
      HiddenTextDetector hiddenTextDetector,
      InjectionScanner scanner,
      SensitiveDataRedactor redactor) {
    this.locator = locator;
    this.properties = properties;
    this.hiddenTextDetector = hiddenTextDetector;
    this.scanner = scanner;
    this.redactor = redactor;
  }

  @Override
  public LoadedDocument load(DocumentSource source) {
    SourceLocation location = locator.locate(source);
    byte[] content = read(location);
    String hash = Digests.sha256Hex(content);
    if (source.checksum() != null && !source.checksum().equals("sha256:" + hash)) {
      throw rejected(SourceRejectedException.Reason.CHECKSUM_MISMATCH, hash);
    }
    Candidate candidate = new Candidate(content, hash, format(location.file(), hash));
    String contentType = contentType(candidate);
    PagedText extracted = extract(candidate);
    String text = extracted.text();
    List<String> metadata = metadata(candidate);
    checkHiddenText(candidate, text, metadata);
    checkMetadata(candidate, metadata);
    String displayName = displayName(location, candidate);
    return redacted(
        location,
        new LoadReport(hash, contentType, Map.of(), RULES_CHECKED),
        extracted,
        displayName);
  }

  private byte[] read(SourceLocation location) {
    if (location.connector() == null) {
      throw rejected(SourceRejectedException.Reason.CONNECTOR_NOT_ALLOWED, null);
    }
    if (location.file() == null) {
      throw rejected(SourceRejectedException.Reason.OUTSIDE_CONNECTOR_ROOT, null);
    }
    if (!Files.isRegularFile(location.file())) {
      throw rejected(SourceRejectedException.Reason.FILE_NOT_FOUND, null);
    }
    return readWithinLimit(location.file());
  }

  // Reading one byte past the limit also catches a file that grew after it was listed.
  private byte[] readWithinLimit(Path file) {
    int limit = Math.toIntExact(properties.maxFileSize().toBytes());
    try (InputStream stream = Files.newInputStream(file)) {
      byte[] content = Files.size(file) > limit ? null : stream.readNBytes(limit + 1);
      if (content == null || content.length > limit) {
        throw rejected(SourceRejectedException.Reason.FILE_TOO_LARGE, null);
      }
      return content;
    } catch (IOException unreadable) {
      throw failed(ExtractionFailedException.Reason.EXTRACTION_FAILED, null);
    }
  }

  private static DocumentFormat format(Path file, String hash) {
    return DocumentFormat.fromFileName(file.getFileName().toString())
        .orElseThrow(() -> rejected(SourceRejectedException.Reason.UNSUPPORTED_TYPE, hash));
  }

  private String contentType(Candidate candidate) {
    String detected;
    try {
      detected = tika.detect(candidate.content());
    } catch (IOException | RuntimeException unreadable) {
      throw failed(ExtractionFailedException.Reason.EXTRACTION_FAILED, candidate.hash());
    }
    if (!candidate.format().mimeTypes().contains(detected)) {
      throw rejected(SourceRejectedException.Reason.TYPE_MISMATCH, candidate.hash());
    }
    return detected;
  }

  private PagedText extract(Candidate candidate) {
    PagedText extracted;
    try {
      extracted = pagedText(candidate);
    } catch (RuntimeException unreadable) {
      throw failed(ExtractionFailedException.Reason.EXTRACTION_FAILED, candidate.hash());
    }
    if (extracted.text().isBlank()) {
      throw failed(ExtractionFailedException.Reason.EMPTY_TEXT, candidate.hash());
    }
    return extracted;
  }

  private PagedText pagedText(Candidate candidate) {
    String extension = candidate.format().name().toLowerCase(Locale.ROOT);
    int maxChars = properties.maxExtractedChars();
    String pageClass =
        switch (candidate.format()) {
          case PDF -> "page";
          case PPTX -> "slide-content";
          default -> null;
        };
    if (pageClass == null) {
      return PagedText.unpaged(clean(tika.text(candidate.content(), extension, maxChars)));
    }
    return PagedText.join(
        tika.pages(candidate.content(), extension, maxChars, pageClass),
        DocumentLoaderService::clean);
  }

  // Zero-width characters are kept here: the hidden-text check has to see them.
  private static String clean(String raw) {
    if (raw == null) {
      return "";
    }
    String unmarked = raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
    String composed = Normalizer.normalize(unmarked, Normalizer.Form.NFC);
    return CONTROL_OR_REPLACEMENT.matcher(composed).replaceAll("");
  }

  private List<String> metadata(Candidate candidate) {
    try {
      return tika.metadata(candidate.content());
    } catch (IOException | TikaException | SAXException | RuntimeException unreadable) {
      throw failed(ExtractionFailedException.Reason.EXTRACTION_FAILED, candidate.hash());
    }
  }

  private void checkHiddenText(Candidate candidate, String text, List<String> metadata) {
    HiddenTextResult hidden;
    try {
      hidden = hiddenTextDetector.detect(candidate.content(), candidate.format());
    } catch (RuntimeException unreadable) {
      throw failed(ExtractionFailedException.Reason.EXTRACTION_FAILED, candidate.hash());
    }
    boolean zeroWidth =
        HiddenTextDetector.containsZeroWidth(text)
            || metadata.stream().anyMatch(HiddenTextDetector::containsZeroWidth);
    if (hidden.found() || zeroWidth) {
      ScanResult scan = scanner.scan(hidden.hiddenText());
      if (zeroWidth && !scan.isStrongMatch()) {
        scan = scanner.scan(text);
      }
      throw quarantined(DocumentQuarantinedException.Reason.HIDDEN_TEXT, "RAG-08", scan, candidate);
    }
    ScanResult layer = scanner.scan(hidden.metadataLayerText());
    if (layer.isStrongMatch()) {
      throw quarantined(
          DocumentQuarantinedException.Reason.INJECTION_IN_METADATA, "RAG-08", layer, candidate);
    }
  }

  private void checkMetadata(Candidate candidate, List<String> metadata) {
    for (String value : metadata) {
      ScanResult scan = scanner.scan(value);
      if (scan.isStrongMatch()) {
        throw quarantined(
            DocumentQuarantinedException.Reason.INJECTION_IN_METADATA, "RAG-07", scan, candidate);
      }
    }
  }

  private static DocumentQuarantinedException quarantined(
      DocumentQuarantinedException.Reason reason,
      String rule,
      ScanResult scan,
      Candidate candidate) {
    Map<String, Integer> matches = new LinkedHashMap<>();
    matches.put(rule, 1);
    if (scan.isStrongMatch()) {
      matches.put("RAG-06", scan.strongMatches());
    }
    return new DocumentQuarantinedException(reason, matches, candidate.hash());
  }

  // A strong match in the file name quarantines the document, like one in its metadata.
  private String displayName(SourceLocation location, Candidate candidate) {
    String name = DisplayName.fileName(location.relativePath());
    for (String form : DisplayName.scannedForms(name)) {
      ScanResult scan = scanner.scan(form);
      if (scan.isStrongMatch()) {
        throw quarantined(
            DocumentQuarantinedException.Reason.INJECTION_IN_METADATA, "RAG-07", scan, candidate);
      }
    }
    return DisplayName.redacted(name, value -> redactor.redact(value).text());
  }

  private LoadedDocument redacted(
      SourceLocation location, LoadReport unredacted, PagedText extracted, String displayName) {
    OffsetRedaction redaction = redactor.redact(extracted.text(), extracted.pageStarts());
    IngestionProperties.Connector connector = location.connector();
    Map<String, Object> metadata =
        Map.of(
            "connector_id", connector.id(),
            "tenant_id", connector.tenantId(),
            "sensitivity_label", connector.sensitivityLabel().value(),
            "allowed_roles", connector.allowedRoles().stream().sorted().toList());
    LoadReport report =
        new LoadReport(
            unredacted.documentHash(),
            unredacted.contentType(),
            redaction.result().counts(),
            unredacted.rulesChecked());
    return new LoadedDocument(
        location.documentId(),
        redaction.result().text(),
        metadata,
        report,
        displayName,
        redaction.offsets());
  }

  private static SourceRejectedException rejected(
      SourceRejectedException.Reason reason, String hash) {
    return new SourceRejectedException(reason, hash);
  }

  private static ExtractionFailedException failed(
      ExtractionFailedException.Reason reason, String hash) {
    return new ExtractionFailedException(reason, hash);
  }
}
