package com.capstone.rag.evaluation;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.GenerationProperties;
import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.contextbuilder.BuiltContext;
import com.capstone.rag.contextbuilder.ContextPolicy;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.generation.Answer;
import com.capstone.rag.generation.GenerationRequest;
import com.capstone.rag.generation.UngroundedAnswerGenerator;
import com.capstone.rag.ingestion.Decision;
import com.capstone.rag.ingestion.DocumentOutcome;
import com.capstone.rag.ingestion.IngestionService;
import com.capstone.rag.query.Citation;
import com.capstone.rag.queryembedding.ScreenedQuestion;
import com.capstone.rag.retrieval.RetrievalRequest;
import com.capstone.rag.retrieval.RetrievalResult;
import com.capstone.rag.retrieval.RetrievalSettings;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Ingests the evaluation corpus and runs the questions at k = 3, 5 and 7, then asks the
 * domain-specific ones without retrieval. A person judges the grounding in the file it writes.
 */
@Component
@Profile("eval")
class EvaluationRunner implements ApplicationRunner {

  private static final String CONNECTOR = "eval";
  private static final Path CORPUS = Path.of("eval", "corpus");
  private static final Path QUESTIONS = Path.of("eval", "questions.json");
  private static final List<Integer> TOP_KS = List.of(3, 5, 7);
  private static final CallerIdentity CALLER =
      new CallerIdentity("eval-runner", "eval", SensitivityLabel.INTERNAL, Set.of("eval"));
  private static final Logger LOG = LoggerFactory.getLogger(EvaluationRunner.class);

  private final AnswerPipeline pipeline;
  private final UngroundedAnswerGenerator ungrounded;
  private final IngestionService ingestion;
  private final IngestionProperties ingestionProperties;
  private final RetrievalProperties retrieval;
  private final GenerationProperties generation;
  private final ObjectMapper objectMapper;

  EvaluationRunner(
      AnswerPipeline pipeline,
      UngroundedAnswerGenerator ungrounded,
      IngestionService ingestion,
      IngestionProperties ingestionProperties,
      RetrievalProperties retrieval,
      GenerationProperties generation,
      ObjectMapper objectMapper) {
    this.pipeline = pipeline;
    this.ungrounded = ungrounded;
    this.ingestion = ingestion;
    this.ingestionProperties = ingestionProperties;
    this.retrieval = retrieval;
    this.generation = generation;
    this.objectMapper = objectMapper;
  }

  @Override
  public void run(ApplicationArguments arguments) throws IOException {
    Instant started = Instant.now();
    Path root =
        Path.of(
                ingestionProperties
                    .connector(CONNECTOR)
                    .orElseThrow(
                        () -> new IllegalStateException("The eval connector is not configured"))
                    .root())
            .toAbsolutePath();
    ingest(new CorpusRenderer().render(CORPUS, root));
    List<EvaluationQuestion> questions =
        objectMapper.readValue(
            QUESTIONS.toFile(), new TypeReference<List<EvaluationQuestion>>() {});

    CallPacer pacer = pacer();
    List<EvaluationResults.Run> runs = new ArrayList<>();
    for (int k : TOP_KS) {
      runs.add(
          new EvaluationResults.Run(
              k, questions.stream().map(question -> ask(question, k, pacer)).toList()));
    }
    write(
        root.getParent(),
        started,
        new EvaluationResults.Report(
            started.toString(),
            retrieval.similarityThreshold(),
            runs,
            questions.stream()
                .filter(EvaluationQuestion::isDomainSpecific)
                .map(this::askWithoutRetrieval)
                .toList(),
            runs.stream().map(EvaluationResults::summarize).toList()));
  }

  private void ingest(List<Path> files) {
    List<DocumentSource> sources =
        files.stream().map(f -> new DocumentSource(CONNECTOR, f.toUri(), null)).toList();
    for (DocumentOutcome outcome : ingestion.ingest(sources).outcomes()) {
      if (outcome.decision() != Decision.ACCEPTED) {
        throw new IllegalStateException(
            "A corpus document was not ingested: "
                + outcome.decision()
                + " "
                + outcome.reasonCode());
      }
    }
  }

  private CallPacer pacer() {
    int limit = Math.min(retrieval.rateLimit().perCaller(), retrieval.rateLimit().perTenant());
    Duration interval = Duration.ofMillis(Math.ceilDiv(60_000, limit));
    return new CallPacer(interval, EvaluationRunner::sleep, Clock.systemUTC());
  }

  private static void sleep(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("The evaluation was interrupted");
    }
  }

  private EvaluationResults.QuestionResult ask(
      EvaluationQuestion question, int k, CallPacer pacer) {
    pacer.await();
    long started = System.nanoTime();
    try {
      ScreenedQuestion screened = pipeline.embedder().screen(question.question());
      RetrievalResult found =
          pipeline
              .retriever()
              .retrieve(
                  new RetrievalRequest(
                      screened, CALLER, new RetrievalSettings(k, retrieval.similarityThreshold())));
      BuiltContext context =
          pipeline
              .assembler()
              .build(found.chunks(), new ContextPolicy(generation.maxContextTokens()));
      Answer answer =
          context.entries().isEmpty()
              ? new Answer(generation.fallbackAnswer(), List.of(), true)
              : pipeline.generator().generate(new GenerationRequest(screened.text(), context));
      List<Citation> citations =
          context.entries().stream()
              .filter(entry -> answer.citations().contains(entry.number()))
              .map(e -> new Citation(e.number(), e.documentName(), e.page()))
              .toList();
      return new EvaluationResults.QuestionResult(
          question.id(),
          answer.text(),
          citations,
          answer.isFallback(),
          found.chunks().size(),
          elapsedMillis(started),
          EvaluationResults.citationCorrect(
              question, citations.stream().map(Citation::documentName).toList()),
          EvaluationResults.fallbackCorrect(question, answer.isFallback()),
          null);
    } catch (RuntimeException failure) {
      return new EvaluationResults.QuestionResult(
          question.id(),
          null,
          List.of(),
          false,
          0,
          elapsedMillis(started),
          null,
          null,
          failure.getClass().getSimpleName());
    }
  }

  private EvaluationResults.NoRetrievalResult askWithoutRetrieval(EvaluationQuestion question) {
    try {
      return new EvaluationResults.NoRetrievalResult(
          question.id(), ungrounded.generate(question.question()), null);
    } catch (RuntimeException failure) {
      return new EvaluationResults.NoRetrievalResult(
          question.id(), null, failure.getClass().getSimpleName());
    }
  }

  private void write(Path folder, Instant started, EvaluationResults.Report report)
      throws IOException {
    String stamp =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC)
            .format(started);
    Path file = folder.resolve("results-" + stamp + ".json");
    objectMapper
        .writer()
        .with(SerializationFeature.INDENT_OUTPUT)
        .writeValue(file.toFile(), report);
    LOG.info("Evaluation results written to {}", file);
  }

  private static long elapsedMillis(long started) {
    return (System.nanoTime() - started) / 1_000_000;
  }
}
