package com.capstone.rag.tools;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Sums one class's surefire and failsafe XML reports, with external entities disabled. */
final class TestReportReader {

  private static final int MAX_MESSAGE_CHARS = 500;
  private static final List<String> FOLDERS = List.of("surefire-reports", "failsafe-reports");

  /** The totals of every report read so far. */
  static final class Totals {
    int tests;
    int failed;
    int errors;
    int skipped;
    BigDecimal seconds = BigDecimal.ZERO;
    final List<Map<String, String>> failures = new ArrayList<>();

    int passed() {
      return tests - failed - errors - skipped;
    }

    double roundedSeconds() {
      return seconds.setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
  }

  private TestReportReader() {}

  static Totals read(Path target, String testClass) throws IOException, SAXException {
    Totals totals = new Totals();
    for (String folder : FOLDERS) {
      Path directory = target.resolve(folder);
      if (!Files.isDirectory(directory)) {
        continue;
      }
      try (DirectoryStream<Path> reports =
          Files.newDirectoryStream(directory, "TEST-*." + testClass + ".xml")) {
        for (Path report : reports) {
          add(parse(report), totals);
        }
      }
    }
    return totals;
  }

  private static Element parse(Path report) throws IOException, SAXException {
    return builder().parse(report.toFile()).getDocumentElement();
  }

  private static DocumentBuilder builder() {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      DocumentBuilder builder = factory.newDocumentBuilder();
      // The default handler keeps the parser from printing its own errors to stderr.
      builder.setErrorHandler(new DefaultHandler());
      return builder;
    } catch (ParserConfigurationException unsupported) {
      throw new IllegalStateException("The XML parser can't be secured", unsupported);
    }
  }

  private static void add(Element suite, Totals totals) throws SAXException {
    try {
      totals.tests += number(suite, "tests");
      totals.failed += number(suite, "failures");
      totals.errors += number(suite, "errors");
      totals.skipped += number(suite, "skipped");
      totals.seconds =
          totals.seconds.add(new BigDecimal(suite.getAttribute("time").replace(",", "")));
    } catch (NumberFormatException malformed) {
      throw new SAXException("A report total is not a number");
    }
    NodeList cases = suite.getElementsByTagName("testcase");
    for (int index = 0; index < cases.getLength(); index++) {
      addFailure((Element) cases.item(index), totals);
    }
  }

  private static int number(Element suite, String attribute) {
    return Integer.parseInt(suite.getAttribute(attribute));
  }

  private static void addFailure(Element testCase, Totals totals) {
    for (String kind : List.of("failure", "error")) {
      NodeList found = testCase.getElementsByTagName(kind);
      if (found.getLength() > 0) {
        Element failure = (Element) found.item(0);
        totals.failures.add(
            Map.of(
                "test", testCase.getAttribute("name"),
                "type", failure.getAttribute("type"),
                "message", shorten(failure.getAttribute("message"))));
        return;
      }
    }
  }

  private static String shorten(String message) {
    String safe = ErrorText.redact(message);
    return safe.length() <= MAX_MESSAGE_CHARS ? safe : safe.substring(0, MAX_MESSAGE_CHARS);
  }
}
