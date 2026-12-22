package com.capstone.rag.generation;

import com.capstone.rag.config.GenerationProperties;
import com.capstone.rag.contextbuilder.ContextEntry;
import com.capstone.rag.screening.DelimiterEscaper;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Spec 08: the question and context go in the user message, never in the instructions (PI-12). */
@Service
public class GenerationService implements AnswerGenerator {

  private final CheckedModelCall model;
  private final PromptTemplates templates;
  private final String fallback;

  GenerationService(
      CheckedModelCall model, PromptTemplates templates, GenerationProperties properties) {
    this.model = model;
    this.templates = templates;
    this.fallback = properties.fallbackAnswer();
  }

  @Override
  public Answer generate(GenerationRequest request) {
    String user =
        "<question>\n"
            + DelimiterEscaper.escape(request.question())
            + "\n</question>\n"
            + request.context().dataBlock();
    String output = model.call(templates.answerSystem(), user);
    return CitationParser.parse(
        output,
        request.context().entries().stream().map(ContextEntry::number).collect(Collectors.toSet()),
        fallback);
  }
}
