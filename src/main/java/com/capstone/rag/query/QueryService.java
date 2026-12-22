package com.capstone.rag.query;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.GenerationProperties;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.contextbuilder.BuiltContext;
import com.capstone.rag.contextbuilder.ContextEntry;
import com.capstone.rag.contextbuilder.ContextPolicy;
import com.capstone.rag.generation.Answer;
import com.capstone.rag.generation.AnswerWithheldException;
import com.capstone.rag.generation.GenerationRequest;
import com.capstone.rag.queryembedding.InjectionDetectedException;
import com.capstone.rag.queryembedding.ScreenedQuestion;
import com.capstone.rag.retrieval.RateLimitExceededException;
import com.capstone.rag.retrieval.RetrievalRequest;
import com.capstone.rag.retrieval.RetrievalResult;
import com.capstone.rag.retrieval.RetrievalSettings;
import com.capstone.rag.web.RequestIdFilter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/** Screen, retrieve, build the context, generate, and audit whatever happened. */
@Service
public class QueryService {

  private static final String SECRET_NOTICE =
      "A secret-like value was removed from your question. Rotate it.";
  private static final String PERSONAL_DATA_NOTICE =
      "Personal data was removed from your question.";
  private static final String SECRET = "SECRET";
  private static final Logger LOG = LoggerFactory.getLogger(QueryService.class);

  private final QueryStages stages;
  private final RetrievalAuditLog audit;
  private final RetrievalSettings settings;
  private final ContextPolicy contextPolicy;
  private final String fallback;

  QueryService(
      QueryStages stages,
      RetrievalAuditLog audit,
      RetrievalProperties retrieval,
      GenerationProperties generation) {
    this.stages = stages;
    this.audit = audit;
    this.settings = new RetrievalSettings(retrieval.topK(), retrieval.similarityThreshold());
    this.contextPolicy = new ContextPolicy(generation.maxContextTokens());
    this.fallback = generation.fallbackAnswer();
  }

  /** What is known about one question so far, for its audit row. */
  private static final class Trace {

    private final long started = System.nanoTime();
    private RetrievalResult retrieval = RetrievalResult.empty();
    private List<ContextEntry> injected = List.of();
    private Outcome outcome = Outcome.FAILED;

    long elapsedMillis() {
      return (System.nanoTime() - started) / 1_000_000;
    }
  }

  public QueryResult answer(String question, CallerIdentity caller) {
    Trace trace = new Trace();
    ScreenedQuestion screened = screen(question, caller, trace);
    try {
      Answer answer = generate(screened, caller, trace);
      RAGResponse response =
          new RAGResponse(answer.text(), sources(answer, trace.injected), trace.elapsedMillis());
      return new QueryResult(response, notices(screened));
    } catch (RateLimitExceededException refused) {
      trace.outcome = Outcome.RATE_LIMITED;
      throw refused;
    } catch (AnswerWithheldException withheld) {
      trace.outcome = Outcome.WITHHELD;
      throw withheld;
    } finally {
      record(question, caller, trace);
    }
  }

  // A blank or over-long question is a bad request and leaves no record; a refused one does.
  private ScreenedQuestion screen(String question, CallerIdentity caller, Trace trace) {
    try {
      return stages.embedder().screen(question);
    } catch (InjectionDetectedException refused) {
      trace.outcome = Outcome.REJECTED;
      record(question, caller, trace);
      throw refused;
    }
  }

  private Answer generate(ScreenedQuestion screened, CallerIdentity caller, Trace trace) {
    trace.retrieval = stages.retriever().retrieve(new RetrievalRequest(screened, caller, settings));
    if (trace.retrieval.chunks().isEmpty()) {
      return noContext(trace);
    }
    BuiltContext context = stages.assembler().build(trace.retrieval.chunks(), contextPolicy);
    if (context.entries().isEmpty()) {
      return noContext(trace);
    }
    trace.injected = context.entries();
    Answer answer = stages.generator().generate(new GenerationRequest(screened.text(), context));
    trace.outcome = answer.isFallback() ? Outcome.NOT_GROUNDED : Outcome.ANSWERED;
    return answer;
  }

  // Without context the model isn't asked (D13).
  private Answer noContext(Trace trace) {
    trace.outcome = Outcome.NO_CONTEXT;
    return new Answer(fallback, List.of(), true);
  }

  private static List<Citation> sources(Answer answer, List<ContextEntry> entries) {
    return entries.stream()
        .filter(entry -> answer.citations().contains(entry.number()))
        .map(entry -> new Citation(entry.number(), entry.documentName(), entry.page()))
        .toList();
  }

  private static List<String> notices(ScreenedQuestion screened) {
    List<String> notices = new ArrayList<>();
    if (screened.redactions().containsKey(SECRET)) {
      notices.add(SECRET_NOTICE);
    }
    if (screened.redactions().keySet().stream().anyMatch(type -> !SECRET.equals(type))) {
      notices.add(PERSONAL_DATA_NOTICE);
    }
    return notices;
  }

  private void record(String question, CallerIdentity caller, Trace trace) {
    String current = MDC.get(RequestIdFilter.MDC_KEY);
    UUID requestId = current == null ? UUID.randomUUID() : UUID.fromString(current);
    try {
      audit.record(
          new AuditEntry(
              requestId,
              question,
              caller,
              settings,
              trace.retrieval,
              trace.injected,
              trace.outcome,
              trace.elapsedMillis()));
    } catch (RuntimeException failure) {
      // The answer doesn't change because its record couldn't be written.
      LOG.error(
          "Audit write failed: requestId={} error={}",
          requestId,
          failure.getClass().getSimpleName());
    }
  }
}
