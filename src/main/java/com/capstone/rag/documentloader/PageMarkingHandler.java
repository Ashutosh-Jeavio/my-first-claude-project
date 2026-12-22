package com.capstone.rag.documentloader;

import org.apache.tika.sax.ContentHandlerDecorator;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;

/** Writes a marker where Tika starts a page or slide. A marker in the document is blanked. */
class PageMarkingHandler extends ContentHandlerDecorator {

  static final char MARKER = '\uE000';
  private static final char[] BREAK = {'\n', MARKER, '\n'};

  private final String pageClass;

  PageMarkingHandler(ContentHandler handler, String pageClass) {
    super(handler);
    this.pageClass = pageClass;
  }

  @Override
  public void startElement(String uri, String localName, String qualifiedName, Attributes atts)
      throws SAXException {
    super.startElement(uri, localName, qualifiedName, atts);
    if ("div".equals(localName) && pageClass.equals(atts.getValue("class"))) {
      super.characters(BREAK, 0, BREAK.length);
    }
  }

  @Override
  public void characters(char[] text, int start, int length) throws SAXException {
    char[] copy = new char[length];
    for (int at = 0; at < length; at++) {
      char value = text[start + at];
      copy[at] = value == MARKER ? ' ' : value;
    }
    super.characters(copy, 0, length);
  }
}
