package com.capstone.rag.generation;

import com.capstone.rag.screening.DelimiterEscaper;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Asks the model with no context, for the evaluation's no-retrieval run only (D27). */
@Component
@Profile("eval")
public class UngroundedAnswerGenerator {

  private final CheckedModelCall model;
  private final PromptTemplates templates;

  UngroundedAnswerGenerator(CheckedModelCall model, PromptTemplates templates) {
    this.model = model;
    this.templates = templates;
  }

  public String generate(String question) {
    return model.call(
        templates.ungroundedSystem(),
        "<question>\n" + DelimiterEscaper.escape(question) + "\n</question>");
  }
}
