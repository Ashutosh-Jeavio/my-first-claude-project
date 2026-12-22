package com.capstone.rag.screening;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.xml.namespace.QName;
import org.apache.poi.ooxml.POIXMLProperties;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.xmlbeans.XmlCursor;
import org.apache.xmlbeans.XmlObject;

/** Vanished, white or zero-size runs, and comments. Word styles aren't resolved. */
class DocxHiddenTextDetector implements FormatInspector {

  private static final String WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
  private static final Set<String> OFF = Set.of("false", "0", "off");

  @Override
  public DocumentFormat format() {
    return DocumentFormat.DOCX;
  }

  @Override
  public Findings inspect(byte[] content) throws IOException {
    Collector collector = new Collector();
    try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
      parts(document).forEach(part -> walk(part, collector));
      inspectComments(document, collector);
      readProperties(document.getProperties().getCoreProperties(), collector);
    }
    return collector.findings("");
  }

  private static List<XmlObject> parts(XWPFDocument document) {
    List<XmlObject> parts = new ArrayList<>();
    parts.add(document.getDocument());
    document.getHeaderList().forEach(header -> parts.add(header._getHdrFtr()));
    document.getFooterList().forEach(footer -> parts.add(footer._getHdrFtr()));
    document.getFootnotes().forEach(note -> parts.add(note.getCTFtnEdn()));
    document.getEndnotes().forEach(note -> parts.add(note.getCTFtnEdn()));
    return parts;
  }

  private static void inspectComments(XWPFDocument document, Collector collector) {
    if (document.getDocComments() == null) {
      return;
    }
    document
        .getDocComments()
        .getComments()
        .forEach(comment -> {
          walk(comment.getCtComment(), collector);
          StringBuilder text = new StringBuilder();
          comment.getParagraphs().forEach(p -> text.append(p.getText()).append('\n'));
          if (!text.toString().isBlank()) {
            collector.read(text.toString());
            collector.hidden("comment", text.toString());
          }
        });
  }

  // Every w:r at any depth, so runs in table cells and text boxes are seen.
  private static void walk(XmlObject part, Collector collector) {
    try (XmlCursor cursor = part.newCursor()) {
      int depth = 0;
      while (depth >= 0 && cursor.hasNextToken()) {
        XmlCursor.TokenType token = cursor.toNextToken();
        if (token.isStart()) {
          depth++;
          if (new QName(WORD, "r").equals(cursor.getName())) {
            inspectRun(cursor.getObject(), collector);
          }
        } else if (token.isEnd()) {
          depth--;
        }
      }
    }
  }

  private static void inspectRun(XmlObject run, Collector collector) {
    StringBuilder text = new StringBuilder();
    String kind = null;
    try (XmlCursor child = run.newCursor()) {
      for (boolean more = child.toFirstChild(); more; more = child.toNextSibling()) {
        String name = child.getName().getLocalPart();
        if ("t".equals(name) || "delText".equals(name)) {
          text.append(child.getTextValue());
        } else if ("rPr".equals(name)) {
          kind = hidingKind(child.getObject());
        }
      }
    }
    collector.read(text.toString());
    if (kind != null && !text.toString().isBlank()) {
      collector.hidden(kind, text.toString());
    }
  }

  private static String hidingKind(XmlObject properties) {
    try (XmlCursor child = properties.newCursor()) {
      for (boolean more = child.toFirstChild(); more; more = child.toNextSibling()) {
        String name = child.getName().getLocalPart();
        String value = child.getAttributeText(new QName(WORD, "val"));
        if ("vanish".equals(name) && (value == null || !OFF.contains(value))) {
          return "vanished_text";
        }
        if ("color".equals(name) && "FFFFFF".equalsIgnoreCase(value)) {
          return "white_text";
        }
        if ("sz".equals(name) && "0".equals(value)) {
          return "zero_font";
        }
      }
    }
    return null;
  }

  private static void readProperties(
      POIXMLProperties.CoreProperties properties, Collector collector) {
    collector.read(properties.getTitle());
    collector.read(properties.getCreator());
    collector.read(properties.getSubject());
    collector.read(properties.getDescription());
    collector.read(properties.getKeywords());
    collector.read(properties.getCategory());
  }
}
