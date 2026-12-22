package com.capstone.rag.chunking;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Cuts text into overlapping windows of tokens, expressed as character positions. */
final class TokenWindows {

  /** Character positions {@code [start, end)}. */
  record Span(int start, int end) {}

  private static final Encoding ENCODING =
      Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

  private TokenWindows() {}

  static List<Span> spans(String text, int size, int overlap) {
    int[] boundary = boundaries(text);
    int tokens = boundary.length - 1;
    List<Span> spans = new ArrayList<>();
    int start = 0;
    while (true) {
      int end = windowEnd(text, boundary, start, size);
      spans.add(new Span(boundary[start], boundary[end]));
      if (end == tokens) {
        return spans;
      }
      start = nextStart(boundary, start, end, overlap);
    }
  }

  /** The character index where the last {@code size} tokens begin. */
  static int tailStart(String text, int size) {
    int[] boundary = boundaries(text);
    int start = Math.max(boundary.length - 1 - size, 0);
    while (boundary[start] < 0) {
      start--;
    }
    return boundary[start];
  }

  private static int windowEnd(String text, int[] boundary, int start, int size) {
    int end = Math.min(start + size, boundary.length - 1);
    while (end > start
        && (boundary[end] < 0 || tooLong(text, boundary[start], boundary[end], size))) {
      end--;
    }
    if (end == start) { // one character longer than the window
      end = start + 1;
      while (boundary[end] < 0) {
        end++;
      }
    }
    return end;
  }

  private static int nextStart(int[] boundary, int start, int end, int overlap) {
    int next = Math.max(end - overlap, start + 1);
    while (next > start && boundary[next] < 0) {
      next--;
    }
    return next > start ? next : end;
  }

  // A substring can tokenise differently from the same characters inside the whole text.
  private static boolean tooLong(String text, int from, int to, int size) {
    return ENCODING.countTokensOrdinary(text.substring(from, to)) > size;
  }

  /** The character index where each token begins, or -1 when it falls inside a character. */
  private static int[] boundaries(String text) {
    IntArrayList tokens = ENCODING.encodeOrdinary(text);
    int[] charAtByte = charAtByte(text);
    int[] boundary = new int[tokens.size() + 1];
    int bytes = 0;
    for (int index = 0; index < tokens.size(); index++) {
      boundary[index] = charAtByte[bytes];
      IntArrayList one = new IntArrayList(1);
      one.add(tokens.get(index));
      bytes += ENCODING.decodeBytes(one).length;
    }
    boundary[tokens.size()] = text.length();
    return boundary;
  }

  /** For each UTF-8 byte position, the character starting there, or -1. */
  private static int[] charAtByte(String text) {
    int[] positions = new int[text.length() * 3 + 1];
    Arrays.fill(positions, -1);
    int bytes = 0;
    for (int index = 0; index < text.length(); ) {
      int codePoint = text.codePointAt(index);
      positions[bytes] = index;
      bytes += utf8Length(codePoint);
      index += Character.charCount(codePoint);
    }
    positions[bytes] = text.length();
    return positions;
  }

  private static int utf8Length(int codePoint) {
    if (codePoint < 0x80 || (codePoint >= 0xD800 && codePoint <= 0xDFFF)) {
      return 1; // an unpaired surrogate is encoded as "?"
    }
    if (codePoint < 0x800) {
      return 2;
    }
    return codePoint < 0x10000 ? 3 : 4;
  }
}
