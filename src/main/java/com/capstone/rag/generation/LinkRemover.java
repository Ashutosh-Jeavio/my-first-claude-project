package com.capstone.rag.generation;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Replaces anything that could send a reader, or a rendering client, elsewhere (PI-23). Every
 * quantifier is bounded, so hostile output can't make matching slow.
 */
final class LinkRemover {

  private static final String MARKER = "[link removed]";
  private static final String REST = "[^\\s<>\"')\\]]";

  private static final List<Pattern> LINKS =
      List.of(
          // Markdown links and images.
          link("!?\\[[^\\[\\]\\n]{0,500}\\]\\(\\s{0,10}[^)\\n]{0,2000}\\)"),
          // Markdown reference definitions.
          link(
              "\\[[^\\[\\]\\n]{1,200}\\]:[ \\t]{0,10}(?:https?:|ftp:|data:|//|www\\.)"
                  + "[^\\s]{0,2000}"),
          link(
              "<\\s{0,5}(?:img|a|iframe|script|link|object|embed|video|audio|source|svg|form|meta|"
                  + "base)\\b[^<>\\n]{0,2000}>?"),
          link("\\b(?:https?|ftps?|wss?|file|mailto|javascript|vbscript|tel):" + REST + "{1,2000}"),
          link("\\bdata:(?:[a-z]{1,40}/[a-z0-9+.-]{1,80})?[;,]" + REST + "{0,2000}"),
          link("\\bwww\\." + REST + "{1,2000}"),
          // Protocol-relative addresses.
          link("(?<![:/\\w])//[a-z0-9-]{1,63}(?:\\.[a-z0-9-]{1,63}){1,20}" + REST + "{0,2000}"));

  private LinkRemover() {}

  static String remove(String text) {
    String cleaned = text;
    for (Pattern link : LINKS) {
      cleaned = link.matcher(cleaned).replaceAll(MARKER);
    }
    return cleaned;
  }

  private static Pattern link(String regex) {
    return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
  }
}
