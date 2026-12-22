package com.capstone.rag.evaluation;

import com.capstone.rag.query.Citation;
import java.util.List;
import java.util.function.Predicate;

/** The shape of the results file, and the checks that need no person. */
final class EvaluationResults {

  record QuestionResult(
      String questionId,
      String answer,
      List<Citation> citations,
      boolean isFallback,
      int retrievedCount,
      long latencyMs,
      Boolean citationCorrect,
      Boolean fallbackCorrect,
      String error) {}

  record Run(int k, List<QuestionResult> results) {}

  record NoRetrievalResult(String questionId, String answer, String error) {}

  record Summary(
      int k,
      int questions,
      int citationChecked,
      int citationCorrect,
      int fallbackCorrect,
      int errors) {}

  record Report(
      String startedAt,
      double similarityThreshold,
      List<Run> runs,
      List<NoRetrievalResult> noRetrieval,
      List<Summary> summaries) {}

  private EvaluationResults() {}

  /** Null for a question with no right source to cite. */
  static Boolean citationCorrect(EvaluationQuestion question, List<String> cited) {
    if (!question.isAnswerable()) {
      return null;
    }
    return !cited.isEmpty() && question.expectedDocuments().containsAll(cited);
  }

  static boolean fallbackCorrect(EvaluationQuestion question, boolean isFallback) {
    return isFallback != question.isAnswerable();
  }

  static Summary summarize(Run run) {
    return new Summary(
        run.k(),
        run.results().size(),
        count(run, result -> result.citationCorrect() != null),
        count(run, result -> Boolean.TRUE.equals(result.citationCorrect())),
        count(run, result -> Boolean.TRUE.equals(result.fallbackCorrect())),
        count(run, result -> result.error() != null));
  }

  private static int count(Run run, Predicate<QuestionResult> matching) {
    return (int) run.results().stream().filter(matching).count();
  }
}
