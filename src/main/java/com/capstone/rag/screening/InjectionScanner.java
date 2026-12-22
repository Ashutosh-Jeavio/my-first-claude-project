package com.capstone.rag.screening;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Matches text against {@link InjectionPatternLibrary}. */
@Component
public class InjectionScanner {

  private final Encoding encoding =
      Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

  public ScanResult scan(String text) {
    String normalized = TextNormalizer.normalize(text);
    Set<String> categories = new TreeSet<>();
    int strongMatches = 0;
    for (InjectionPatternLibrary.Signature signature : InjectionPatternLibrary.STRONG) {
      int matches = (int) signature.pattern().matcher(normalized).results().count();
      if (matches > 0) {
        categories.add(signature.category());
        strongMatches += matches;
      }
    }
    return new ScanResult(
        Set.copyOf(categories),
        strongMatches,
        weakTokens(normalized),
        encoding.countTokensOrdinary(normalized));
  }

  private int weakTokens(String normalized) {
    int tokens = 0;
    for (Pattern pattern : InjectionPatternLibrary.WEAK) {
      Matcher matcher = pattern.matcher(normalized);
      while (matcher.find()) {
        tokens += encoding.countTokensOrdinary(" " + matcher.group());
      }
    }
    return tokens;
  }
}
