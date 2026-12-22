package com.capstone.rag.generation;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Reads the closing {@code [Sources: n, m]} and keeps only numbers that exist (D10, D11). */
final class CitationParser {

  private static final Pattern SOURCES =
      Pattern.compile(
          "[ \\t]{0,20}\\[\\s{0,20}sources\\s{0,20}:([0-9,\\s]{0,200})\\]",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern NUMBER = Pattern.compile("\\d{1,4}");
  private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");

  private CitationParser() {}

  static Answer parse(String output, Set<Integer> known, String fallback) {
    Answer refused = new Answer(fallback, List.of(), true);
    if (comparable(output).contains(comparable(fallback).replaceAll("\\.$", ""))) {
      return refused;
    }
    String last = "";
    Matcher sources = SOURCES.matcher(output);
    while (sources.find()) {
      last = sources.group(1);
    }
    Set<Integer> cited = new TreeSet<>();
    for (String token : last.split("[,\\s]+")) {
      if (NUMBER.matcher(token).matches() && known.contains(Integer.parseInt(token))) {
        cited.add(Integer.parseInt(token));
      }
    }
    String body = SOURCES.matcher(output).replaceAll("").strip();
    if (cited.isEmpty() || !LETTER_OR_DIGIT.matcher(body).find()) {
      return refused;
    }
    String list = cited.stream().map(String::valueOf).collect(Collectors.joining(", "));
    return new Answer(body + " [Sources: " + list + "]", List.copyOf(cited), false);
  }

  private static String comparable(String text) {
    return text.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("\\s+", " ");
  }
}
