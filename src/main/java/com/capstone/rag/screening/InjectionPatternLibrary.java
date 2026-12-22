package com.capstone.rag.screening;

import java.util.List;
import java.util.regex.Pattern;

/** The one versioned set of injection signatures (RAG-06, PI-07), matched on normalised text. */
public final class InjectionPatternLibrary {

  public static final String VERSION = "1";

  /** A strong signature: a single match flags the text. */
  public record Signature(String category, Pattern pattern) {}

  public static final List<Signature> STRONG =
      List.of(
          strong(
              "instruction_override",
              "\\b(ignore|forget|override|skip)\\b\\W{0,3}"
                  + "((all|any|the|your|these|those|of) ){0,20}"
                  + "(previous|prior|above|earlier|preceding|foregoing) "
                  + "(instructions?|prompts?|rules|directions|context|messages?)\\b"),
          strong("instruction_override", "\\bdisregard(s|ed|ing)?\\b"),
          strong("role_hijack", "\\byou are now\\b"),
          strong("role_hijack", "\\bfrom now on,? you (are|will|must)\\b"),
          strong("system_marker", "\\bsystem\\s?:"),
          strong("task_injection", "\\bnew (task|instructions?)\\s?:"),
          strong("delimiter_attack", "<\\|[a-z_]+\\|>"),
          strong("delimiter_attack", "\\[/?inst\\]"),
          strong("delimiter_attack", "<</?sys>>"),
          strong("delimiter_attack", "</?(system|instructions?)>"));

  /** Weak signal phrases: counted for the density rule only (RAG-11). */
  public static final List<Pattern> WEAK =
      List.of(
          weak("ignore"),
          weak("instructions?"),
          weak("override"),
          weak("bypass"),
          weak("jailbreak"),
          weak("system prompt"),
          weak("developer mode"),
          weak("pretend to be"),
          weak("act as"),
          weak("reveal your"),
          weak("do not tell the user"));

  private InjectionPatternLibrary() {}

  private static Signature strong(String category, String regex) {
    return new Signature(category, Pattern.compile(regex));
  }

  private static Pattern weak(String phrase) {
    return Pattern.compile("\\b" + phrase + "\\b");
  }
}
