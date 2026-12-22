package com.capstone.rag.screening;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * Finds card numbers inside runs of digit groups, so a card followed by its expiry or code, or
 * preceded by a reference number, is still found.
 */
final class CardNumbers {

  private static final Pattern GROUP = Pattern.compile("\\d+");
  private static final int MIN_DIGITS = 13;
  private static final int MAX_DIGITS = 19;

  // How printed card numbers are grouped. One unbroken run is accepted too.
  private static final Set<List<Integer>> CARD_GROUPINGS =
      Set.of(List.of(4, 4, 4, 4), List.of(4, 4, 4, 4, 3), List.of(4, 6, 5), List.of(4, 6, 4));
  private static final Pattern YEAR = Pattern.compile("(19|20)\\d\\d");

  /** Character positions {@code [start, end)} of one card number. */
  record Span(int start, int end) {}

  private CardNumbers() {}

  // Runs are joined by hand: a regex repeating a group overflows the stack on a long table.
  static List<Span> find(String text) {
    List<Span> cards = new ArrayList<>();
    List<MatchResult> run = new ArrayList<>();
    for (MatchResult group : GROUP.matcher(text).results().toList()) {
      if (!run.isEmpty() && !joined(text, run.getLast().end(), group.start())) {
        findInRun(text, run, cards);
        run.clear();
      }
      run.add(group);
    }
    findInRun(text, run, cards);
    return cards;
  }

  private static boolean joined(String text, int end, int start) {
    return start == end + 1 && (text.charAt(end) == ' ' || text.charAt(end) == '-');
  }

  // From each group, the longest stretch of whole groups that passes the check digit.
  // A group tied by a hyphen to something outside the run is left out.
  private static void findInRun(String text, List<MatchResult> run, List<Span> cards) {
    int from = 0;
    int to = run.size();
    if (to > from && run.get(from).start() > 0 && text.charAt(run.get(from).start() - 1) == '-') {
      from++;
    }
    if (to > from
        && run.get(to - 1).end() < text.length()
        && text.charAt(run.get(to - 1).end()) == '-') {
      to--;
    }
    List<MatchResult> groups = run.subList(from, to);
    int first = 0;
    while (first < groups.size()) {
      int last = longestCard(groups, first);
      if (last < 0) {
        first++;
      } else {
        cards.add(new Span(groups.get(first).start(), groups.get(last).end()));
        first = last + 1;
      }
    }
  }

  private static int longestCard(List<MatchResult> groups, int first) {
    StringBuilder digits = new StringBuilder();
    int longest = -1;
    for (int last = first; last < groups.size(); last++) {
      digits.append(groups.get(last).group());
      if (digits.length() > MAX_DIGITS) {
        break;
      }
      if (digits.length() >= MIN_DIGITS
          && isCardShaped(groups.subList(first, last + 1))
          && ChecksumDigits.isLuhnValid(digits.toString())) {
        longest = last;
      }
    }
    return longest;
  }

  // A list of years passes the check digit now and then; no card network starts with 19 or 20.
  private static boolean isCardShaped(List<MatchResult> groups) {
    if (groups.size() == 1) {
      return true;
    }
    List<Integer> lengths = groups.stream().map(group -> group.group().length()).toList();
    return CARD_GROUPINGS.contains(lengths)
        && !groups.stream().allMatch(group -> YEAR.matcher(group.group()).matches());
  }
}
