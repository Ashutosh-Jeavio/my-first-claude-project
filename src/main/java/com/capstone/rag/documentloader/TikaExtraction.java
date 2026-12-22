package com.capstone.rag.documentloader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.tika.detect.DefaultDetector;
import org.apache.tika.detect.Detector;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.ai.reader.ExtractedTextFormatter;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** The calls into Tika: type detection, text and the metadata fields that are scanned. */
class TikaExtraction {

  private static final Set<String> SCANNED_FIELDS =
      Set.of(
          "title",
          "dc:title",
          "pdf:docinfo:title",
          "author",
          "meta:author",
          "dc:creator",
          "pdf:docinfo:creator",
          "description",
          "dc:description",
          "subject",
          "dc:subject",
          "cp:subject",
          "pdf:docinfo:subject",
          "keywords",
          "meta:keyword",
          "cp:keywords",
          "pdf:docinfo:keywords",
          "comment",
          "comments",
          "w:comments");

  private final Detector detector = new DefaultDetector();

  /** The MIME type from the content alone, with no file name hint. */
  String detect(byte[] content) throws IOException {
    try (TikaInputStream stream = TikaInputStream.get(content)) {
      return detector.detect(stream, new Metadata()).getBaseType().toString();
    }
  }

  /** Throws once the text passes {@code maxChars}: a small file can expand enormously. */
  String text(byte[] content, String extension, int maxChars) {
    return read(content, extension, new BodyContentHandler(maxChars));
  }

  /**
   * The text of each page or slide, which Tika marks as a {@code div} of {@code pageClass}.
   * Anything before the first one belongs to the first page.
   */
  List<String> pages(byte[] content, String extension, int maxChars, String pageClass) {
    String output =
        read(
            content,
            extension,
            new PageMarkingHandler(new BodyContentHandler(maxChars), pageClass));
    List<String> parts = Arrays.asList(output.split(String.valueOf(PageMarkingHandler.MARKER), -1));
    if (parts.size() == 1) {
      return parts;
    }
    List<String> pages = new ArrayList<>(parts.subList(1, parts.size()));
    pages.set(0, parts.get(0) + pages.get(0));
    return pages;
  }

  private static String read(byte[] content, String extension, ContentHandler handler) {
    ByteArrayResource resource =
        new ByteArrayResource(content) {
          // The reader needs a name to label the source, and fails without one.
          @Override
          public String getFilename() {
            return "document." + extension;
          }
        };
    TikaDocumentReader reader =
        new TikaDocumentReader(resource, handler, ExtractedTextFormatter.defaults());
    return reader.get().get(0).getText();
  }

  List<String> metadata(byte[] content) throws IOException, TikaException, SAXException {
    Metadata metadata = new Metadata();
    try (TikaInputStream stream = TikaInputStream.get(content)) {
      new AutoDetectParser().parse(stream, new DefaultHandler(), metadata, new ParseContext());
    }
    List<String> values = new ArrayList<>();
    for (String name : metadata.names()) {
      if (SCANNED_FIELDS.contains(name.toLowerCase(Locale.ROOT))) {
        values.addAll(List.of(metadata.getValues(name)));
      }
    }
    return values;
  }
}
