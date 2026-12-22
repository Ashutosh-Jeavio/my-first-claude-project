package com.capstone.rag.chunking;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.documentloader.Digests;
import com.capstone.rag.documentloader.LoadedDocument;
import com.capstone.rag.screening.DocumentQuarantinedException;
import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.ScanResult;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Scans the whole text, splits it into token windows and screens each chunk. */
@Component
public class ChunkingService implements Chunker {

  private final RagProperties.Chunking settings;
  private final InjectionScanner scanner;
  private final ChunkScreener screener;

  public ChunkingService(
      RagProperties properties, InjectionScanner scanner, ChunkScreener screener) {
    this.settings = properties.chunking();
    this.scanner = scanner;
    this.screener = screener;
  }

  @Override
  public ChunkingResult chunk(LoadedDocument document) {
    String text = document.text();
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("A document without text can't be chunked");
    }
    ScanResult scan = scanner.scan(text);
    if (scan.isStrongMatch()) {
      throw new DocumentQuarantinedException(
          DocumentQuarantinedException.Reason.INJECTION_IN_TEXT,
          Map.of("RAG-06", scan.strongMatches()),
          document.report().documentHash());
    }
    List<Chunk> chunks = new ArrayList<>();
    for (TokenWindows.Span span : TokenWindows.spans(text, settings.size(), settings.overlap())) {
      chunks.add(chunk(document, chunks.size(), span));
    }
    return screener.screen(chunks, settings.overlap());
  }

  private static Chunk chunk(LoadedDocument document, int ordinal, TokenWindows.Span span) {
    Map<String, Object> metadata = new LinkedHashMap<>();
    metadata.put("document_id", document.documentId());
    metadata.put("chunk_index", ordinal);
    metadata.put("char_start", span.start());
    metadata.put("char_end", span.end());
    for (String key : List.of("tenant_id", "sensitivity_label", "allowed_roles")) {
      metadata.put(key, document.metadata().get(key));
    }
    return new Chunk(
        chunkId(document.documentId(), ordinal),
        document.documentId(),
        ordinal,
        span.start(),
        span.end(),
        document.text().substring(span.start(), span.end()),
        metadata);
  }

  // A version 8 UUID from SHA-256, so the same chunk of the same document keeps its ID.
  private static String chunkId(String documentId, int ordinal) {
    byte[] bytes = Digests.sha256(documentId + ":" + ordinal);
    bytes[6] = (byte) ((bytes[6] & 0x0F) | 0x80);
    bytes[8] = (byte) ((bytes[8] & 0x3F) | 0x80);
    ByteBuffer buffer = ByteBuffer.wrap(bytes);
    return new UUID(buffer.getLong(), buffer.getLong()).toString();
  }
}
