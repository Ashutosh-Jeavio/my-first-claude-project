package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.ChunkingResult;
import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.documentloader.Digests;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.documentloader.ExtractionFailedException;
import com.capstone.rag.documentloader.LoadedDocument;
import com.capstone.rag.documentloader.SourceLocator;
import com.capstone.rag.documentloader.SourceRejectedException;
import com.capstone.rag.embedding.EmbeddedChunk;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import com.capstone.rag.screening.DocumentQuarantinedException;
import com.capstone.rag.vectorstore.MissingMetadataException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

/** Load, chunk, embed and store, one document at a time; a failure never stops the batch. */
@Service
class DefaultIngestionService implements IngestionService {

  private static final Logger LOG = LoggerFactory.getLogger(DefaultIngestionService.class);
  private static final String STORE_FAILED = "STORE_FAILED";

  private final SourceLocator locator;
  private final IngestionPipeline pipeline;
  private final DocumentWriter writer;
  private final OutcomeRecorder recorder;
  private final int maxBatchSize;

  DefaultIngestionService(
      SourceLocator locator,
      IngestionPipeline pipeline,
      DocumentWriter writer,
      OutcomeRecorder recorder,
      IngestionProperties properties) {
    this.locator = locator;
    this.pipeline = pipeline;
    this.writer = writer;
    this.recorder = recorder;
    this.maxBatchSize = properties.maxBatchSize();
  }

  @Override
  public IngestionReport ingest(List<DocumentSource> sources) {
    if (sources.size() > maxBatchSize) {
      throw new BatchTooLargeException(sources.size(), maxBatchSize);
    }
    List<DocumentOutcome> outcomes = sources.stream().map(this::ingestOne).toList();
    summarise(outcomes);
    return new IngestionReport(outcomes);
  }

  // The catch order is the design's decision table.
  private DocumentOutcome ingestOne(DocumentSource source) {
    DocumentAttempt attempt = new DocumentAttempt(source, fallbackId(source));
    try {
      return store(source, attempt);
    } catch (SourceRejectedException rejected) {
      attempt.failedWith(rejected.documentHash(), Map.of());
      return outcome(attempt, Decision.REJECTED, rejected.reasonCode());
    } catch (ExtractionFailedException unreadable) {
      attempt.failedWith(unreadable.documentHash(), Map.of());
      return outcome(attempt, Decision.REJECTED, unreadable.reasonCode());
    } catch (DocumentQuarantinedException flagged) {
      return quarantine(attempt, flagged);
    } catch (VoyageEmbeddingException failure) {
      return outcome(attempt, Decision.FAILED, "EMBEDDING_FAILED");
    } catch (MissingMetadataException failure) {
      return outcome(attempt, Decision.FAILED, "MISSING_ACCESS_METADATA");
    } catch (DataAccessException | TransactionException failure) {
      return outcome(attempt, Decision.FAILED, STORE_FAILED);
    } catch (RuntimeException unexpected) {
      return internalError(attempt, unexpected);
    }
  }

  private DocumentOutcome store(DocumentSource source, DocumentAttempt attempt) {
    attempt.located(locator.locate(source));
    LoadedDocument document = pipeline.loader().load(source);
    attempt.loaded(document);
    ChunkingResult chunks = pipeline.chunker().chunk(document);
    attempt.chunked(chunks);
    List<EmbeddedChunk> embedded = pipeline.embedder().embed(chunks.accepted());
    writer.replaceDocument(
        attempt.source(), new Replacement(attempt.record(), embedded, chunks.quarantined()));
    return recorder.record(
        attempt.entry(Decision.ACCEPTED, null, embedded.size(), chunks.quarantined().size()));
  }

  private DocumentOutcome quarantine(
      DocumentAttempt attempt, DocumentQuarantinedException flagged) {
    attempt.failedWith(flagged.documentHash(), flagged.ruleMatches());
    try {
      writer.quarantineDocument(attempt.source(), flagged.ruleIds());
    } catch (DataAccessException | TransactionException failure) {
      return outcome(attempt, Decision.FAILED, STORE_FAILED);
    } catch (RuntimeException unexpected) {
      return internalError(attempt, unexpected);
    }
    return outcome(attempt, Decision.QUARANTINED, flagged.reasonCode());
  }

  private DocumentOutcome internalError(DocumentAttempt attempt, RuntimeException unexpected) {
    // The class name only: an unknown exception's message can quote content or a path.
    LOG.error(
        "Unexpected error: document={} error={}",
        attempt.documentId(),
        unexpected.getClass().getSimpleName());
    return outcome(attempt, Decision.FAILED, "INTERNAL_ERROR");
  }

  private DocumentOutcome outcome(DocumentAttempt attempt, Decision decision, String reason) {
    return recorder.record(attempt.entry(decision, reason, 0, 0));
  }

  // Used until the source is located, so that every audit row has a document ID.
  private static String fallbackId(DocumentSource source) {
    String path = source.uri().normalize().getPath();
    String key = source.connectorId() + "\n" + (path == null ? source.uri() : path);
    return Digests.sha256Hex(key.getBytes(StandardCharsets.UTF_8));
  }

  private static void summarise(List<DocumentOutcome> outcomes) {
    LOG.info(
        "Batch ingested: documents={} accepted={} rejected={} quarantined={} failed={}",
        outcomes.size(),
        count(outcomes, Decision.ACCEPTED),
        count(outcomes, Decision.REJECTED),
        count(outcomes, Decision.QUARANTINED),
        count(outcomes, Decision.FAILED));
  }

  private static long count(List<DocumentOutcome> outcomes, Decision decision) {
    return outcomes.stream().filter(outcome -> outcome.decision() == decision).count();
  }
}
