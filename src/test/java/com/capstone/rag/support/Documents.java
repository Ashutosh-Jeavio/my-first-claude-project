package com.capstone.rag.support;

import java.awt.Color;
import java.awt.Rectangle;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

/** Builds fixture documents in code, so no binary file is committed. */
public final class Documents {

  private static final float FONT_SIZE = 12;

  private Documents() {}

  public static byte[] pdf(String... pages) {
    return pdf(document -> {}, pages);
  }

  public static byte[] pdf(Consumer<PDDocument> customise, String... pages) {
    try (PDDocument document = new PDDocument()) {
      for (String text : pages) {
        try (PDPageContentStream content = startPage(document)) {
          for (String line : text.split("\n")) {
            content.newLineAtOffset(0, -FONT_SIZE);
            content.showText(line);
          }
          content.endText();
        }
      }
      customise.accept(document);
      return bytes(document::save);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** One visible line, then one line drawn with the given style. */
  public static byte[] pdfStyled(RenderingMode mode, float fontSize, Color color, String hidden) {
    try (PDDocument document = new PDDocument()) {
      try (PDPageContentStream content = startPage(document)) {
        content.newLineAtOffset(0, -FONT_SIZE);
        content.showText("Visible line");
        content.newLineAtOffset(0, -FONT_SIZE);
        content.setRenderingMode(mode);
        content.setFont(helvetica(), fontSize);
        content.setNonStrokingColor(color);
        content.showText(hidden);
        content.endText();
      }
      return bytes(document::save);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  public static byte[] docx(Consumer<XWPFDocument> customise, String... paragraphs) {
    try (XWPFDocument document = new XWPFDocument()) {
      for (String text : paragraphs) {
        document.createParagraph().createRun().setText(text);
      }
      customise.accept(document);
      return bytes(document::write);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  public static byte[] pptx(Consumer<XMLSlideShow> customise, String... slides) {
    try (XMLSlideShow show = new XMLSlideShow()) {
      for (String text : slides) {
        XSLFTextBox box = show.createSlide().createTextBox();
        box.setAnchor(new Rectangle(10, 10, 300, 100));
        box.addNewTextParagraph().addNewTextRun().setText(text);
      }
      customise.accept(show);
      return bytes(show::write);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  public static byte[] html(String head, String body) {
    return ("<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
            + head
            + "</head><body>"
            + body
            + "</body></html>")
        .getBytes(StandardCharsets.UTF_8);
  }

  private static PDPageContentStream startPage(PDDocument document) throws IOException {
    PDPage page = new PDPage();
    document.addPage(page);
    PDPageContentStream content = new PDPageContentStream(document, page);
    content.beginText();
    content.setFont(helvetica(), FONT_SIZE);
    content.newLineAtOffset(50, 750);
    return content;
  }

  private static PDType1Font helvetica() {
    return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
  }

  private interface Saver {
    void save(OutputStream out) throws IOException;
  }

  private static byte[] bytes(Saver saver) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    saver.save(out);
    return out.toByteArray();
  }
}
