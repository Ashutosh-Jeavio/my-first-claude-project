package com.capstone.rag.screening;

import com.capstone.rag.config.ScreeningProperties;
import com.google.i18n.phonenumbers.PhoneNumberMatch;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import java.util.ArrayList;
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
              Pattern.compile("([A-Za-z0-9_.-]{2,40}\\s*[=:]\\s*[\"']?)([^\\s\"',;]{20,})"),
              2,
              SensitiveDataRedactor::looksRandom),
          // The lookbehind and the possessive run keep a long run without an @ linear.
          rule(
              EntityType.EMAIL,
              "(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]++@[A-Za-z0-9.-]{1,253}\\.[A-Za-z]{2,}"));

  // These run after the card pass.
  private static final List<Rule> IDENTITY_RULES =
      List.of(
          checked(
              EntityType.AADHAAR,
              "(?<![\\d-])[2-9]\\d{3}([ -]?)\\d{4}\\1\\d{4}(?![\\d-])",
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
    Map<String, Integer> counts = new LinkedHashMap<>();
    String redacted = text;
    for (Rule rule : RULES) {
      redacted = apply(rule, redacted, counts);
    }
    redacted = redactCards(redacted, counts);
    for (Rule rule : IDENTITY_RULES) {
      redacted = apply(rule, redacted, counts);
    }
    return new RedactionResult(redactPhones(redacted, counts), Map.copyOf(counts));
  }

  private static String apply(Rule rule, String text, Map<String, Integer> counts) {
    Matcher matcher = rule.pattern().matcher(text);
    StringBuilder out = new StringBuilder();
    int copied = 0;
    while (matcher.find()) {
      if (!rule.accepts().test(matcher.group(rule.group()))) {
        continue;
      }
      out.append(text, copied, matcher.start(rule.group())).append(rule.type().marker());
      copied = matcher.end(rule.group());
      counts.merge(rule.type().name(), 1, Integer::sum);
    }
    return out.append(text.substring(copied)).toString();
  }

  private static String redactCards(String text, Map<String, Integer> counts) {
    StringBuilder out = new StringBuilder(text);
    // From the last to the first, so earlier positions stay correct.
    for (CardNumbers.Span card : CardNumbers.find(text).reversed()) {
      out.replace(card.start(), card.end(), EntityType.CREDIT_CARD.marker());
      counts.merge(EntityType.CREDIT_CARD.name(), 1, Integer::sum);
    }
    return out.toString();
  }

  private String redactPhones(String text, Map<String, Integer> counts) {
    List<PhoneNumberMatch> matches = new ArrayList<>();
    PhoneNumberUtil.getInstance()
        .findNumbers(text, region, PhoneNumberUtil.Leniency.VALID, Long.MAX_VALUE)
        .forEach(matches::add);
    StringBuilder out = new StringBuilder(text);
    // From the last to the first, so earlier positions stay correct.
    for (PhoneNumberMatch match : matches.reversed()) {
      out.replace(match.start(), match.end(), EntityType.PHONE.marker());
      counts.merge(EntityType.PHONE.name(), 1, Integer::sum);
    }
    return out.toString();
  }

  private static boolean looksRandom(String value) {
    if (value.startsWith("//")) {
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
