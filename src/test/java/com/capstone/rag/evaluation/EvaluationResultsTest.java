package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class EvaluationResultsTest {

  private static final EvaluationQuestion ANSWERABLE =
      new EvaluationQuestion("q1", "?", List.of("a"), true, false);
  private static final EvaluationQuestion UNANSWERABLE =
      new EvaluationQuestion("q2", "?", List.of(), false, false);

  @Test
  void aCitationIsCorrectWhenEveryCitedDocumentIsExpected() {
    assertThat(EvaluationResults.citationCorrect(ANSWERABLE, List.of("a"))).isTrue();
    assertThat(EvaluationResults.citationCorrect(ANSWERABLE, List.of("a", "a"))).isTrue();
    assertThat(EvaluationResults.citationCorrect(ANSWERABLE, List.of("a", "b"))).isFalse();
    assertThat(EvaluationResults.citationCorrect(ANSWERABLE, List.of())).isFalse();
    assertThat(EvaluationResults.citationCorrect(UNANSWERABLE, List.of("a"))).isNull();
  }

  @Test
  void theFallbackBelongsToUnanswerableQuestionsOnly() {
    assertThat(EvaluationResults.fallbackCorrect(UNANSWERABLE, true)).isTrue();
    assertThat(EvaluationResults.fallbackCorrect(UNANSWERABLE, false)).isFalse();
    assertThat(EvaluationResults.fallbackCorrect(ANSWERABLE, false)).isTrue();
    assertThat(EvaluationResults.fallbackCorrect(ANSWERABLE, true)).isFalse();
  }

  @Test
  void theSummaryCountsChecksAndErrors() {
    EvaluationResults.Summary summary =
        EvaluationResults.summarize(
            new EvaluationResults.Run(
                3,
                List.of(
                    result(true, true, null),
                    result(false, true, null),
                    result(null, false, null),
                    result(null, null, "GenerationFailedException"))));

    assertThat(summary).isEqualTo(new EvaluationResults.Summary(3, 4, 2, 1, 2, 1));
  }

  private static EvaluationResults.QuestionResult result(
      Boolean citationCorrect, Boolean fallbackCorrect, String error) {
    return new EvaluationResults.QuestionResult(
        "q", null, List.of(), false, 0, 0, citationCorrect, fallbackCorrect, error);
  }
}
