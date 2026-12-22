package com.capstone.rag.evaluation;

import java.awt.Rectangle;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Renders the committed text corpus into the formats the loader reads. */
final class CorpusRenderer {

  private static final Pattern FRONT_MATTER =
      Pattern.compile("\\A---\\nformat: (pdf|docx|pptx|html)\\n---\\n");
  private static final String PAGE_BREAK = "---page---";
  private static final int LINE_WIDTH = 90;
  private static final float FONT_SIZE = 12;

  /** One corpus file: the name it is rendered to, its format and its pages of text. */
  record Source(String fileName, String format, List<String> parts) {}

  static Source parse(Path file) {
    try {
      String text = Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
      Matcher header = FRONT_MATTER.matcher(text);
      if (!header.find()) {
        throw new IllegalStateException("A corpus file has no format header");
      }
      String format = header.group(1);
      String name = file.getFileName().toString().replaceFirst("\\.md$", "." + format);
      List<String> parts =
          Stream.of(text.substring(header.end()).split(PAGE_BREAK)).map(String::strip).toList();
      return new Source(name, format, parts);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  List<Path> render(Path corpus, Path output) throws IOException {
    Files.createDirectories(output);
    List<Path> sources;
    try (Stream<Path> files = Files.list(corpus)) {
      sources = files.filter(file -> file.toString().endsWith(".md")).sorted().toList();
    }
    List<Path> rendered = new ArrayList<>();
    for (Path file : sources) {
      Source source = parse(file);
      Path target = output.resolve(source.fileName());
      try (OutputStream out = Files.newOutputStream(target)) {
        switch (source.format()) {
          case "pdf" -> pdf(source.parts(), out);
          case "docx" -> docx(source.parts(), out);
          case "pptx" -> pptx(source.parts(), out);
          default -> html(source.parts(), out);
        }
      }
      rendered.add(target);
    }
    return rendered;
  }

  private static void pdf(List<String> pages, OutputStream out) throws IOException {
    try (PDDocument document = new PDDocument()) {
      PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
      for (String text : pages) {
        PDPage page = new PDPage();
        document.addPage(page);
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(font, FONT_SIZE);
          content.newLineAtOffset(50, 750);
          for (String line : wrapped(text)) {
            content.showText(line);
            content.newLineAtOffset(0, -FONT_SIZE * 1.5f);
          }
          content.endText();
        }
      }
      document.save(out);
    }
  }

  private static List<String> wrapped(String text) {
    List<String> lines = new ArrayList<>();
    for (String paragraph : text.split("\n")) {
      StringBuilder line = new StringBuilder();
      for (String word : paragraph.split(" ")) {
        if (line.length() > 0 && line.length() + word.length() + 1 > LINE_WIDTH) {
          lines.add(line.toString());
          line.setLength(0);
        }
        line.append(line.length() == 0 ? "" : " ").append(word);
      }
      lines.add(line.toString());
    }
    return lines;
  }

  private static void docx(List<String> parts, OutputStream out) throws IOException {
    try (XWPFDocument document = new XWPFDocument()) {
      for (String part : parts) {
        for (String line : part.split("\n")) {
          document.createParagraph().createRun().setText(line);
        }
      }
      document.write(out);
    }
  }

  private static void pptx(List<String> slides, OutputStream out) throws IOException {
    try (XMLSlideShow show = new XMLSlideShow()) {
      for (String text : slides) {
        XSLFTextBox box = show.createSlide().createTextBox();
        box.setAnchor(new Rectangle(20, 20, 640, 400));
        for (String line : text.split("\n")) {
          box.addNewTextParagraph().addNewTextRun().setText(line);
        }
      }
      show.write(out);
    }
  }

  private static void html(List<String> parts, OutputStream out) throws IOException {
    Document document = Document.createShell("");
    Element head = document.head();
    head.appendElement("meta").attr("charset", "utf-8");
    for (String part : parts) {
      for (String line : part.split("\n")) {
        if (!line.isBlank()) {
          document.body().appendElement("p").text(line);
        }
      }
    }
    out.write(document.outerHtml().getBytes(StandardCharsets.UTF_8));
  }
}
