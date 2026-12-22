package com.capstone.rag.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.GenerationProperties;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.contextbuilder.BuiltContext;
import com.capstone.rag.contextbuilder.ContextAssembler;
import com.capstone.rag.contextbuilder.ContextEntry;
import com.capstone.rag.generation.Answer;
import com.capstone.rag.generation.AnswerGenerator;
import com.capstone.rag.generation.AnswerWithheldException;
import com.capstone.rag.generation.GenerationFailedException;
import com.capstone.rag.queryembedding.InjectionDetectedException;
import com.capstone.rag.queryembedding.InvalidQueryException;
import com.capstone.rag.queryembedding.QueryEmbedder;
import com.capstone.rag.queryembedding.ScreenedQuestion;
import com.capstone.rag.retrieval.RateLimitExceededException;
import com.capstone.rag.retrieval.RetrievalRequest;
import com.capstone.rag.retrieval.RetrievalResult;
import com.capstone.rag.retrieval.RetrievalSettings;
import com.capstone.rag.retrieval.RetrievedChunk;
import com.capstone.rag.retrieval.Retriever;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

class QueryServiceTest {

  private static final String FALLBACK = "I don't have enough information to answer this.";
  private static final CallerIdentity CALLER =
      new CallerIdentity("caller", "tenant", SensitivityLabel.INTERNAL, Set.of("employee"));
  private static final ContextEntry FIRST = new ContextEntry(1, "c1", "d1", "a.pdf", 3);
  private static final ContextEntry SECOND = new ContextEntry(2, "c2", "d2", "b.docx", null);

  private final QueryEmbedder embedder = mock(QueryEmbedder.class);
  private final Retriever retriever = mock(Retriever.class);
  private final ContextAssembler assembler = mock(ContextAssembler.class);
  private final AnswerGenerator generator = mock(AnswerGenerator.class);
  private final RetrievalAuditLog audit = mock(RetrievalAuditLog.class);
  private final QueryService service = service(5, 0.75);

  @BeforeEach
  void aQuestionWithAnAnswer() {
    when(embedder.screen(any())).thenReturn(new ScreenedQuestion("question", Map.of()));
    when(retriever.retrieve(any()))
        .thenReturn(new RetrievalResult(List.of(mock(RetrievedChunk.class)), List.of(), List.of()));
    when(assembler.build(any(), any()))
        .thenReturn(new BuiltContext(List.of(FIRST, SECOND), "<context></context>", 5));
    when(generator.generate(any())).thenReturn(new Answer("Yes. [Sources: 2]", List.of(2), false));
  }

  @Test
  void theConfiguredKAndThresholdReachTheRetriever() {
    service(3, 0.5).answer("q", CALLER);
    ArgumentCaptor<RetrievalRequest> request = ArgumentCaptor.forClass(RetrievalRequest.class);
    verify(retriever).retrieve(request.capture());
    assertThat(request.getValue().settings()).isEqualTo(new RetrievalSettings(3, 0.5));
    assertThat(request.getValue().caller()).isEqualTo(CALLER);
  }

  @Test
  void noChunksReturnsTheFallbackWithoutBuildingOrGenerating() {
    when(retriever.retrieve(any())).thenReturn(RetrievalResult.empty());
    RAGResponse response = service.answer("q", CALLER).response();
    assertThat(response.answer()).isEqualTo(FALLBACK);
    assertThat(response.sources()).isEmpty();
    verifyNoInteractions(assembler, generator);
    assertThat(written().outcome()).isEqualTo(Outcome.NO_CONTEXT);
  }

  @Test
  void anEmptyContextReturnsTheFallbackWithoutGenerating() {
    when(assembler.build(any(), any())).thenReturn(BuiltContext.empty());
    assertThat(service.answer("q", CALLER).response().answer()).isEqualTo(FALLBACK);
    verifyNoInteractions(generator);
    assertThat(written().outcome()).isEqualTo(Outcome.NO_CONTEXT);
  }

  @Test
  void citationNumbersBecomeNameAndPage() {
    RAGResponse response = service.answer("q", CALLER).response();
    assertThat(response.sources()).containsExactly(new Citation(2, "b.docx", null));
    assertThat(response.latencyMs()).isNotNegative();
    AuditEntry entry = written();
    assertThat(entry.outcome()).isEqualTo(Outcome.ANSWERED);
    assertThat(entry.injected()).containsExactly(FIRST, SECOND);
    assertThat(entry.question()).isEqualTo("q");
  }

  @Test
  void aRedactedQuestionAddsItsNotices() {
    when(embedder.screen(any()))
        .thenReturn(new ScreenedQuestion("question", Map.of("EMAIL", 1, "SECRET", 1)));
    assertThat(service.answer("q", CALLER).notices())
        .containsExactly(
            "A secret-like value was removed from your question. Rotate it.",
            "Personal data was removed from your question.");
  }

  @Test
  void aCleanQuestionHasNoNotice() {
    assertThat(service.answer("q", CALLER).notices()).isEmpty();
  }

  static Stream<Arguments> failures() {
    return Stream.of(
        arguments("retrieve", new RateLimitExceededException(1), Outcome.RATE_LIMITED),
        arguments("retrieve", new IllegalStateException("x"), Outcome.FAILED),
        arguments(
            "generate",
            new AnswerWithheldException(AnswerWithheldException.Reason.CANARY),
            Outcome.WITHHELD),
        arguments("generate", new GenerationFailedException(), Outcome.FAILED),
        arguments("screen", new InjectionDetectedException(), Outcome.REJECTED));
  }

  @ParameterizedTest
  @MethodSource("failures")
  void everyFailureWritesOneAuditEntryAndStillPropagates(
      String step, RuntimeException failure, Outcome outcome) {
    switch (step) {
      case "screen" -> when(embedder.screen(any())).thenThrow(failure);
      case "retrieve" -> when(retriever.retrieve(any())).thenThrow(failure);
      default -> when(generator.generate(any())).thenThrow(failure);
    }
    assertThatThrownBy(() -> service.answer("q", CALLER)).isSameAs(failure);
    assertThat(written().outcome()).isEqualTo(outcome);
  }

  @Test
  void anUncheckableAnswerIsAuditedAsNotGrounded() {
    when(generator.generate(any())).thenReturn(new Answer(FALLBACK, List.of(), true));
    assertThat(service.answer("q", CALLER).response().sources()).isEmpty();
    assertThat(written().outcome()).isEqualTo(Outcome.NOT_GROUNDED);
  }

  @Test
  void aBlankOrTooLongQuestionWritesNoAuditEntry() {
    when(embedder.screen(any()))
        .thenThrow(new InvalidQueryException(InvalidQueryException.Reason.TOO_LONG));
    assertThatThrownBy(() -> service.answer("q", CALLER)).isInstanceOf(InvalidQueryException.class);
    verify(audit, never()).record(any());
  }

  @Test
  void anAuditWriteFailureDoesNotChangeTheResponse() {
    doThrow(new IllegalStateException("database down")).when(audit).record(any());
    Logger log = (Logger) LoggerFactory.getLogger(QueryService.class);
    ListAppender<ILoggingEvent> events = new ListAppender<>();
    events.start();
    log.addAppender(events);
    try {
      assertThat(service.answer("q", CALLER).response().answer()).isEqualTo("Yes. [Sources: 2]");
    } finally {
      log.detachAppender(events);
    }
    assertThat(events.list).extracting(ILoggingEvent::getLevel).contains(Level.ERROR);
  }

  private AuditEntry written() {
    ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
    verify(audit).record(entry.capture());
    return entry.getValue();
  }

  private QueryService service(int topK, double threshold) {
    return new QueryService(
        new QueryStages(embedder, retriever, assembler, generator),
        audit,
        new RetrievalProperties(topK, threshold, new RetrievalProperties.RateLimit(30, 300)),
        new GenerationProperties(8000, FALLBACK, Duration.ofSeconds(30)));
  }
}
