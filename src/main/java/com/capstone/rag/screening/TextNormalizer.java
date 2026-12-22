package com.capstone.rag.screening;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.parser.Parser;

/** Prepares text for pattern matching only (PI-04, PI-05). Stored text is never changed. */
public final class TextNormalizer {

  private static final Pattern PERCENT_RUN = Pattern.compile("(?:%[0-9a-fA-F]{2})+");
  private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}[\\p{Cc}&&[^\\s]]]");
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  private TextNormalizer() {}

  public static String normalize(String text) {
    String decoded = Parser.unescapeEntities(decodePercent(text), false);
    String composed = Normalizer.normalize(decoded, Normalizer.Form.NFC).replace('\u00A0', ' ');
    String visible = INVISIBLE.matcher(composed).replaceAll("");
    return WHITESPACE.matcher(visible.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
  }

  private static String decodePercent(String text) {
    return PERCENT_RUN
        .matcher(text)
        .replaceAll(run -> Matcher.quoteReplacement(decodeRun(run.group())));
  }

  private static String decodeRun(String run) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    for (int at = 0; at < run.length(); at += 3) {
      bytes.write(Integer.parseInt(run.substring(at + 1, at + 3), 16));
    }
    return bytes.toString(StandardCharsets.UTF_8);
  }
}
