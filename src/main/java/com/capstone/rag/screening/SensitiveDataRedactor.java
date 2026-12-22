package com.capstone.rag.screening;

import com.capstone.rag.config.ScreeningProperties;
import com.google.i18n.phonenumbers.PhoneNumberMatch;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Replaces personal data and secrets with typed markers before chunking (DATA-13, 15, 25). */
@Component
public class SensitiveDataRedactor {

  private static final double SECRET_ENTROPY_BITS = 4.0;
  private static final int MIN_SECRET_LENGTH = 20;
  // A URL with a scheme, a drive letter, or a rooted or relative path. Only well-known top folders
  // count as rooted, because a base64 secret can start with a slash too.
  private static final Pattern PATH_OR_URL =
      Pattern.compile(
          "^([A-Za-z][A-Za-z0-9+.-]{0,30}://|[A-Za-z]:\\\\|\\\\\\\\|\\.{1,2}/|~/"
              + "|/(etc|home|usr|var|opt|srv|tmp|mnt|data|root|Users|Volumes)/)");
  private static final Pattern PATH_SEPARATORS = Pattern.compile("[/\\\\?&#=:@]");

  /** A span to replace, in the positions of the text being scanned. */
  private record Edit(int start, int end) {}

  /** One pattern pass. {@code group} is the part replaced; {@code accepts} validates it. */
  private record Rule(EntityType type, Pattern pattern, int group, Predicate<String> accepts) {}

  private static final List<Rule> RULES =
      List.of(
          rule(
              EntityType.SECRET,
              "(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?(-----END [A-Z ]*PRIVATE KEY-----|\\z)"),
          rule(
              EntityType.SECRET,
              "\\b[a-zA-Z][a-zA-Z0-9+.:-]{0,30}://[^\\s/:@]+:[^\\s/@]+@[^\\s\"']+"),
          rule(
              EntityType.SECRET,
              "\\b[a-zA-Z][a-zA-Z0-9+.:-]{0,30}://[^\\s\"']{0,2000}[?&;](password|pwd)=[^\\s\"']+"),
          rule(
              EntityType.SECRET,
              "(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"),
          rule(EntityType.SECRET, "\\bBearer\\s+(?=[A-Za-z0-9._~+/=-]*\\d)[A-Za-z0-9._~+/=-]{8,}"),
          rule(
              EntityType.SECRET,
              "\\b(sk-[A-Za-z0-9_-]{16,}|ghp_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16})"),
          new Rule(
              EntityType.SECRET,
              Pattern.compile(
                  "(?i)\\b(?:cvv2?|cvc2?|security\\s+code)\\b\\s*(?:is|number)?\\s*[:=#-]?\\s*"
                      + "(\\d{3,4})\\b"),
              1,
              value -> true),
          new Rule(
              EntityType.SECRET,
              Pattern.compile(
                  "([A-Za-z0-9_.-]{2,40}\\s*[=:]\\s*[\"']?)([^\\s\"',;]{"
                      + MIN_SECRET_LENGTH
                      + ",})"),
              2,
              SensitiveDataRedactor::looksRandom),
          // The lookbehind and the possessive run keep a long run without an @ linear.
          rule(
              EntityType.EMAIL,
              "(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]++@[A-Za-z0-9.-]{1,253}\\.[A-Za-z]{2,}"));

  // Four or more years in a row are a table heading, though three of them can pass the check
  // digit. Three years on their own are still treated as a number.
  private static final String YEAR = "(?:19|20)\\d\\d";
  private static final String THREE_YEARS = "(?:" + YEAR + "[ -]){2}" + YEAR;
  private static final String NOT_IN_A_ROW_OF_YEARS =
      "(?!" + THREE_YEARS + "[ -]" + YEAR + "(?!\\d))(?!(?<=" + YEAR + "[ -])" + THREE_YEARS + ")";

  // These run after the card pass.
  private static final List<Rule> IDENTITY_RULES =
      List.of(
          checked(
              EntityType.AADHAAR,
              "(?<![\\d-])" + NOT_IN_A_ROW_OF_YEARS + "[2-9]\\d{3}([ -]?)\\d{4}\\1\\d{4}(?![\\d-])",
              value -> ChecksumDigits.isVerhoeffValid(digitsOf(value))),
          rule(
              EntityType.SSN,
              "(?<![\\d-])(?!000|666|9\\d\\d)\\d{3}([- ])(?!00)\\d{2}\\1(?!0000)\\d{4}(?![\\d-])"),
          rule(EntityType.PAN, "\\b[A-Z]{5}\\d{4}[A-Z]\\b"),
          rule(EntityType.PASSPORT, "\\b[A-Z]\\d{7}\\b"));

  private final String region;

  public SensitiveDataRedactor(ScreeningProperties properties) {
    this.region = properties.phoneDefaultRegion();
  }

  public RedactionResult redact(String text) {
    return redact(text, List.of()).result();
  }

  /** Redacts and moves each offset, ascending in {@code text}, to where its text now is. */
  public OffsetRedaction redact(String text, List<Integer> offsets) {
    Map<String, Integer> counts = new LinkedHashMap<>();
    int[] moved = offsets.stream().mapToInt(Integer::intValue).toArray();
    String redacted = text;
    for (Rule rule : RULES) {
      redacted = apply(rule, redacted, counts, moved);
    }
    redacted = redactCards(redacted, counts, moved);
    for (Rule rule : IDENTITY_RULES) {
      redacted = apply(rule, redacted, counts, moved);
    }
    redacted = redactPhones(redacted, counts, moved);
    // Offsets inside one replaced span would otherwise meet.
    for (int at = 1; at < moved.length; at++) {
      moved[at] = Math.max(moved[at], moved[at - 1] + 1);
    }
    return new OffsetRedaction(
        new RedactionResult(redacted, Map.copyOf(counts)), Arrays.stream(moved).boxed().toList());
  }

  private static String apply(Rule rule, String text, Map<String, Integer> counts, int[] offsets) {
    Matcher matcher = rule.pattern().matcher(text);
    List<Edit> edits = new ArrayList<>();
    boolean found = matcher.find();
    while (found) {
      if (!rule.accepts().test(matcher.group(rule.group()))) {
        // A rejected Aadhaar candidate may hide a real one starting at its next group.
        found =
            rule.type() == EntityType.AADHAAR ? matcher.find(matcher.start() + 1) : matcher.find();
        continue;
      }
      edits.add(new Edit(matcher.start(rule.group()), matcher.end(rule.group())));
      found = matcher.find();
    }
    return replace(text, edits, rule.type(), counts, offsets);
  }

  private static String redactCards(String text, Map<String, Integer> counts, int[] offsets) {
    List<Edit> edits =
        CardNumbers.find(text).stream().map(card -> new Edit(card.start(), card.end())).toList();
    return replace(text, edits, EntityType.CREDIT_CARD, counts, offsets);
  }

  private String redactPhones(String text, Map<String, Integer> counts, int[] offsets) {
    List<Edit> edits = new ArrayList<>();
    PhoneNumberUtil.getInstance()
        .findNumbers(text, region, PhoneNumberUtil.Leniency.VALID, Long.MAX_VALUE)
        .forEach((PhoneNumberMatch match) -> edits.add(new Edit(match.start(), match.end())));
    return replace(text, edits, EntityType.PHONE, counts, offsets);
  }

  // The spans are ascending and don't overlap.
  private static String replace(
      String text, List<Edit> edits, EntityType type, Map<String, Integer> counts, int[] offsets) {
    if (edits.isEmpty()) {
      return text;
    }
    StringBuilder out = new StringBuilder();
    int copied = 0;
    for (Edit edit : edits) {
      out.append(text, copied, edit.start()).append(type.marker());
      copied = edit.end();
    }
    counts.merge(type.name(), edits.size(), Integer::sum);
    for (int at = 0; at < offsets.length; at++) {
      offsets[at] = shift(offsets[at], edits, type.marker().length());
    }
    return out.append(text.substring(copied)).toString();
  }

  private static int shift(int offset, List<Edit> edits, int markerLength) {
    int delta = 0;
    for (Edit edit : edits) {
      if (edit.end() <= offset) {
        delta += markerLength - (edit.end() - edit.start());
      } else if (edit.start() < offset) {
        return edit.start() + delta + Math.min(offset - edit.start(), markerLength);
      } else {
        break;
      }
    }
    return offset + delta;
  }

  // A URL or file path mixes enough characters to pass as random, so its parts are judged one
  // by one: a token inside it is still caught.
  private static boolean looksRandom(String value) {
    // What follows the colon of a bare URL.
    if (value.startsWith("//")) {
      return false;
    }
    if (PATH_OR_URL.matcher(value).find()) {
      return PATH_SEPARATORS.splitAsStream(value).anyMatch(SensitiveDataRedactor::isHighEntropy);
    }
    return isHighEntropy(value);
  }

  private static boolean isHighEntropy(String value) {
    if (value.length() < MIN_SECRET_LENGTH) {
      return false;
    }
    double bits =
        value
            .chars()
            .boxed()
            .collect(Collectors.groupingBy(code -> code, Collectors.counting()))
            .values()
            .stream()
            .mapToDouble(count -> (double) count / value.length())
            .map(share -> -share * Math.log(share) / Math.log(2))
            .sum();
    return bits > SECRET_ENTROPY_BITS;
  }

  private static String digitsOf(String value) {
    return value.replaceAll("\\D", "");
  }

  private static Rule rule(EntityType type, String regex) {
    return new Rule(type, Pattern.compile(regex), 0, value -> true);
  }

  private static Rule checked(EntityType type, String regex, Predicate<String> accepts) {
    return new Rule(type, Pattern.compile(regex), 0, accepts);
  }
}
