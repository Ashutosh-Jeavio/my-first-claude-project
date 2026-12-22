package com.capstone.rag.screening;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Comments, the {@code hidden} attribute and hiding inline styles. Stylesheets aren't resolved. */
class HtmlHiddenTextDetector implements FormatInspector {

  private static final Pattern ZERO_FONT =
      Pattern.compile("(^|;)font-size:0(\\.0+)?([a-z%]+)?(!important)?(;|$)");
  private static final Pattern WHITE_TEXT =
      Pattern.compile("(^|;)color:(#fff|#ffffff|white|rgb\\(255,255,255\\))(!important)?(;|$)");

  @Override
  public DocumentFormat format() {
    return DocumentFormat.HTML;
  }

  @Override
  public Findings inspect(byte[] content) throws IOException {
    Document document = Jsoup.parse(new ByteArrayInputStream(content), null, "");
    Collector collector = new Collector();
    collector.read(document.wholeText());
    collector.read(document.title());
    document.select("meta[content]").forEach(meta -> collector.read(meta.attr("content")));
    document.forEachNode(node -> {
      if (node instanceof Comment comment) {
        inspectComment(comment.getData(), collector);
      } else if (node instanceof Element element) {
        inspectElement(element, collector);
      }
    });
    return collector.findings("");
  }

  private static void inspectComment(String data, Collector collector) {
    // jsoup reads an XML declaration as a comment starting with "?".
    if (!data.isBlank() && !data.startsWith("?")) {
      collector.read(data);
      collector.hidden("comment", data);
    }
  }

  private static void inspectElement(Element element, Collector collector) {
    // Reading the text of every element would be quadratic on a deeply nested page.
    boolean mayHide = element.hasAttr("hidden") || element.hasAttr("style");
    if (!mayHide || element.text().isBlank()) {
      return;
    }
    String style = element.attr("style").replaceAll("\\s", "").toLowerCase(Locale.ROOT);
    if (element.hasAttr("hidden")) {
      collector.hidden("hidden_attribute", element.text());
    } else if (style.contains("display:none") || style.contains("visibility:hidden")) {
      collector.hidden("hidden_style", element.text());
    } else if (ZERO_FONT.matcher(style).find()) {
      collector.hidden("zero_font", element.text());
    } else if (WHITE_TEXT.matcher(style).find()) {
      collector.hidden("white_text", element.text());
    }
  }
}
