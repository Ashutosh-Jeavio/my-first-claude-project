package com.capstone.rag.screening;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.ooxml.POIXMLProperties;
import org.apache.poi.sl.usermodel.PaintStyle;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

/** White or zero-size runs, and hidden slides. */
class PptxHiddenTextDetector implements FormatInspector {

  @Override
  public DocumentFormat format() {
    return DocumentFormat.PPTX;
  }

  @Override
  public Findings inspect(byte[] content) throws IOException {
    Collector collector = new Collector();
    try (XMLSlideShow show = new XMLSlideShow(new ByteArrayInputStream(content))) {
      for (XSLFSlide slide : show.getSlides()) {
        inspectShapes(slide.getShapes(), slide.isHidden(), collector);
      }
      readProperties(show.getProperties().getCoreProperties(), collector);
    }
    return collector.findings("");
  }

  private static void inspectShapes(
      List<XSLFShape> shapes, boolean onHiddenSlide, Collector collector) {
    for (XSLFShape shape : shapes) {
      if (shape instanceof XSLFGroupShape group) {
        inspectShapes(group.getShapes(), onHiddenSlide, collector);
      } else if (shape instanceof XSLFTable table) {
        table
            .getRows()
            .forEach(
                row -> row.getCells().forEach(cell -> inspectText(cell, onHiddenSlide, collector)));
      } else if (shape instanceof XSLFTextShape text) {
        inspectText(text, onHiddenSlide, collector);
      }
    }
  }

  private static void inspectText(XSLFTextShape shape, boolean onHiddenSlide, Collector collector) {
    shape
        .getTextParagraphs()
        .forEach(paragraph ->
            paragraph.getTextRuns().forEach(run -> inspectRun(run, onHiddenSlide, collector)));
  }

  private static void inspectRun(XSLFTextRun run, boolean onHiddenSlide, Collector collector) {
    String text = run.getRawText();
    collector.read(text);
    if (text == null || text.isBlank()) {
      return;
    }
    if (onHiddenSlide) {
      collector.hidden("hidden_slide", text);
    } else if (isWhite(run.getFontColor())) {
      collector.hidden("white_text", text);
    } else if (run.getFontSize() != null && run.getFontSize() == 0) {
      collector.hidden("zero_font", text);
    }
  }

  private static boolean isWhite(PaintStyle paint) {
    return paint instanceof PaintStyle.SolidPaint solid
        && Color.WHITE.equals(solid.getSolidColor().getColor());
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
