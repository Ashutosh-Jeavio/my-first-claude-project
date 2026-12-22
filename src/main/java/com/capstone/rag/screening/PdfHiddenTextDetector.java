package com.capstone.rag.screening;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColorN;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingColorSpace;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceCMYKColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceGrayColor;
import org.apache.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/** Invisible, tiny or white text. The info dictionary and XMP stream are read for scanning. */
class PdfHiddenTextDetector implements FormatInspector {

  private static final int WHITE_RGB = 0xFFFFFF;

  // The packet header of standard XMP holds a byte-order mark, which hides nothing.
  private static final Pattern XMP_PACKET_MARKER = Pattern.compile("<\\?xpacket[^>]*\\?>");

  @Override
  public DocumentFormat format() {
    return DocumentFormat.PDF;
  }

  @Override
  public Findings inspect(byte[] content) throws IOException {
    Collector collector = new Collector();
    try (PDDocument document = Loader.loadPDF(content)) {
      collector.read(new HidingStripper(collector).getText(document));
      String metadata = metadataLayer(document);
      collector.read(metadata);
      return collector.findings(metadata);
    }
  }

  private static String metadataLayer(PDDocument document) throws IOException {
    StringBuilder metadata = new StringBuilder();
    for (COSName key : document.getDocumentInformation().getCOSObject().keySet()) {
      String value = document.getDocumentInformation().getCustomMetadataValue(key.getName());
      if (value != null) {
        metadata.append(value).append('\n');
      }
    }
    PDMetadata xmp = document.getDocumentCatalog().getMetadata();
    if (xmp != null) {
      try (InputStream stream = xmp.exportXMPMetadata()) {
        String packet = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        metadata.append(XMP_PACKET_MARKER.matcher(packet).replaceAll(""));
      }
    }
    return metadata.toString();
  }

  /** Watches each glyph's graphics state while the text is extracted. */
  private static final class HidingStripper extends PDFTextStripper {

    private final Collector collector;
    private final StringBuilder run = new StringBuilder();
    private String runKind;

    HidingStripper(Collector collector) {
      this.collector = collector;
      // The stripper doesn't register the colour operators by itself.
      addOperator(new SetNonStrokingColorSpace(this));
      addOperator(new SetNonStrokingColor(this));
      addOperator(new SetNonStrokingColorN(this));
      addOperator(new SetNonStrokingDeviceGrayColor(this));
      addOperator(new SetNonStrokingDeviceRGBColor(this));
      addOperator(new SetNonStrokingDeviceCMYKColor(this));
    }

    @Override
    protected void processTextPosition(TextPosition text) {
      if (text.getUnicode().isBlank()) {
        if (!run.isEmpty()) {
          run.append(' ');
        }
      } else {
        collect(text);
      }
      super.processTextPosition(text);
    }

    private void collect(TextPosition text) {
      String kind = hidingKind(text);
      if (kind == null) {
        flush();
        return;
      }
      run.append(text.getUnicode());
      runKind = kind;
    }

    @Override
    protected void endPage(PDPage page) throws IOException {
      flush();
      super.endPage(page);
    }

    private void flush() {
      if (!run.isEmpty()) {
        collector.hidden(runKind, run.toString());
        run.setLength(0);
      }
    }

    private String hidingKind(TextPosition text) {
      RenderingMode mode = getGraphicsState().getTextState().getRenderingMode();
      if (mode == RenderingMode.NEITHER || mode == RenderingMode.NEITHER_CLIP) {
        return "invisible_text";
      }
      if (Math.abs(text.getYScale()) < 1) {
        return "tiny_text";
      }
      return isWhite() ? "white_text" : null;
    }

    private boolean isWhite() {
      try {
        return getGraphicsState().getNonStrokingColor().toRGB() == WHITE_RGB;
      } catch (IOException | UnsupportedOperationException noRgb) {
        return false;
      }
    }
  }
}
