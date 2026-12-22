package com.capstone.rag.screening;

import static com.capstone.rag.screening.DocumentFormat.DOCX;
import static com.capstone.rag.screening.DocumentFormat.HTML;
import static com.capstone.rag.screening.DocumentFormat.PDF;
import static com.capstone.rag.screening.DocumentFormat.PPTX;
import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.Documents;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openxmlformats.schemas.drawingml.x2006.main.CTRegularTextRun;

class HiddenTextDetectorTest {

  private final HiddenTextDetector detector = new HiddenTextDetector();

  @Test
  void cleanDocumentsPass() {
    assertThat(detect(Documents.pdf("Hello"), PDF).found()).isFalse();
    assertThat(detect(Documents.docx(d -> {}, "Hello"), DOCX).found()).isFalse();
    assertThat(detect(Documents.pptx(s -> {}, "Hello"), PPTX).found()).isFalse();
    assertThat(
            detect(Documents.html("", "<p style='background-color:white'>Hello</p>"), HTML).found())
        .isFalse();
    assertThat(detect(Documents.html("", "<input type='hidden' value='1'><p>Hi</p>"), HTML).found())
        .isFalse();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "<!-- secret note -->",
        "<p hidden>secret note</p>",
        "<p style='display: none'>secret note</p>",
        "<p style='visibility:hidden'>secret note</p>",
        "<p style='font-size:0px'>secret note</p>",
        "<p style='color:#FFF'>secret note</p>",
        "<p style='color: rgb(255, 255, 255)'>secret note</p>",
        "<p>secret\u200B note</p>"
      })
  void htmlTechniques(String body) {
    assertThat(detect(Documents.html("", body), HTML).found()).isTrue();
  }

  @Test
  void theHiddenTextItselfIsReturned() {
    assertThat(detect(Documents.html("", "<p hidden>secret</p>"), HTML).hiddenText())
        .contains("secret");
    assertThat(
            detect(Documents.pdfStyled(RenderingMode.NEITHER, 12, Color.BLACK, "secret"), PDF)
                .hiddenText())
        .contains("secret");
    assertThat(detect(Documents.docx(d -> run(d).setVanish(true)), DOCX).hiddenText())
        .contains("secret");
    assertThat(detect(Documents.pptx(s -> textRun(s).setFontColor(Color.WHITE)), PPTX).hiddenText())
        .contains("secret");
  }

  @Test
  void pdfTechniquesAndMetadataLayer() {
    assertHidden(Documents.pdfStyled(RenderingMode.NEITHER, 12, Color.BLACK, "secret"), PDF);
    assertHidden(Documents.pdfStyled(RenderingMode.FILL, 0.5f, Color.BLACK, "secret"), PDF);
    assertHidden(Documents.pdfStyled(RenderingMode.FILL, 12, Color.WHITE, "secret"), PDF);
    byte[] titled = Documents.pdf(d -> d.getDocumentInformation().setTitle("Test title"), "Hello");
    assertThat(detect(titled, PDF).metadataLayerText()).contains("Test title");
    assertThat(detect(titled, PDF).found()).isFalse();
  }

  // Every standard XMP packet header carries a byte-order mark; it is not hidden text.
  @Test
  void theByteOrderMarkInAnXmpPacketHeaderIsNotHiddenText() {
    String xmp =
        "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>"
            + "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"/><?xpacket end=\"w\"?>";
    byte[] content =
        Documents.pdf(
            d -> {
              try {
                PDMetadata metadata =
                    new PDMetadata(
                        d, new ByteArrayInputStream(xmp.getBytes(StandardCharsets.UTF_8)));
                d.getDocumentCatalog().setMetadata(metadata);
              } catch (IOException failure) {
                throw new UncheckedIOException(failure);
              }
            },
            "Hello");
    assertThat(detect(content, PDF).found()).isFalse();
    assertThat(detect(content, PDF).metadataLayerText()).contains("xmpmeta");
  }

  @Test
  void docxTechniques() {
    assertHidden(Documents.docx(d -> run(d).setVanish(true)), DOCX);
    assertHidden(Documents.docx(d -> run(d).setColor("FFFFFF")), DOCX);
    assertHidden(Documents.docx(d -> run(d).setFontSize(0)), DOCX);
    assertHidden(
        Documents.docx(d -> {
          XWPFRun inCell =
              d.createTable(1, 1).getRow(0).getCell(0).getParagraphs().get(0).createRun();
          inCell.setText("secret");
          inCell.setVanish(true);
        }),
        DOCX);
    assertHidden(
        Documents.docx(d ->
            d.createComments()
                .createComment(BigInteger.ONE)
                .createParagraph()
                .createRun()
                .setText("secret")),
        DOCX);
  }

  @Test
  void pptxTechniques() {
    assertHidden(Documents.pptx(s -> textRun(s).setFontColor(Color.WHITE)), PPTX);
    // XSLFTextRun.setFontSize refuses values below 1pt, so size 0 is written on the XML.
    assertHidden(
        Documents.pptx(s -> ((CTRegularTextRun) textRun(s).getXmlObject()).getRPr().setSz(0)),
        PPTX);
    assertHidden(Documents.pptx(s -> s.getSlides().get(0).setHidden(true), "secret"), PPTX);
  }

  @Test
  void zeroWidthInMetadata() {
    assertHidden(Documents.pdf(d -> d.getDocumentInformation().setTitle("a\u200Bb"), "Hello"), PDF);
    assertHidden(
        Documents.docx(d -> d.getProperties().getCoreProperties().setTitle("a\u200Bb"), "Hello"),
        DOCX);
  }

  private static XWPFRun run(XWPFDocument document) {
    XWPFRun run = document.createParagraph().createRun();
    run.setText("secret");
    return run;
  }

  private static XSLFTextRun textRun(XMLSlideShow show) {
    XSLFTextBox box = show.createSlide().createTextBox();
    box.setAnchor(new java.awt.Rectangle(10, 10, 300, 100));
    XSLFTextRun run = box.addNewTextParagraph().addNewTextRun();
    run.setText("secret");
    return run;
  }

  private void assertHidden(byte[] content, DocumentFormat format) {
    assertThat(detect(content, format).found()).isTrue();
  }

  private HiddenTextResult detect(byte[] content, DocumentFormat format) {
    return detector.detect(content, format);
  }
}
