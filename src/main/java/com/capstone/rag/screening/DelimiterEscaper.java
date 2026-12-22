package com.capstone.rag.screening;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Defuses the delimiters of a prompt inside untrusted text, without removing anything (PI-06). */
public final class DelimiterEscaper {

  private static final Pattern SEQUENCE =
      Pattern.compile("\"\"\"|-{3,}|={3,}|<\\||\\[/?INST\\]", Pattern.CASE_INSENSITIVE);
  private static final Pattern OWN_TAG =
      Pattern.compile("<(?=\\s*/?\\s*(context|question)\\b)", Pattern.CASE_INSENSITIVE);

  private DelimiterEscaper() {}

  public static String escape(String text) {
    String escaped =
        SEQUENCE
            .matcher(text)
            .replaceAll(found -> Matcher.quoteReplacement(backslashed(found.group())));
    return OWN_TAG.matcher(escaped).replaceAll("&lt;");
  }

  private static String backslashed(String sequence) {
    StringBuilder out = new StringBuilder();
    sequence.chars().forEach(character -> out.append('\\').append((char) character));
    return out.toString();
  }
}
