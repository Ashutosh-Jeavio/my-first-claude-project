# 02 Chunking

## 1. Purpose & responsibility
Package: `com.capstone.rag.chunking`.

Chunking splits a loaded document into overlapping chunks and screens them for injected instructions.

It does not extract text, create embeddings or store chunks.

## 2. Interface
```java
package com.capstone.rag.chunking;

public interface Chunker {
  ChunkingResult chunk(LoadedDocument document);
}

public record Chunk(
    String chunkId,
    String documentId,
    int ordinal,
    int startOffset,
    int endOffset,
    String text,
    Map<String, Object> metadata) {}

public record QuarantinedChunk(Chunk chunk, Set<String> ruleIds) {}

public record ChunkingResult(List<Chunk> accepted, List<QuarantinedChunk> quarantined) {}
```

`chunk` throws `IllegalArgumentException` for a document with no text and `DocumentQuarantinedException` when the full-text scan matches.

## 3. Behaviour & rules
1. Chunks are 512 tokens long with 50 tokens of overlap, counted with `JTokkitTokenCountEstimator`. `ordinal` starts at 0 and follows the text order.
2. Every chunk carries its document's `tenant_id`, `sensitivity_label` and `allowed_roles`, plus `document_id`, `chunk_index`, `char_start` and `char_end`. `[startOffset, endOffset)` are character positions in the redacted text, and `text` is that substring.
   The chunk ID is a version 8 UUID made from the first 16 bytes of SHA-256(`documentId:ordinal`).
3. **RAG-06** The full text is scanned before splitting and each chunk after splitting, with the same injection pattern library used for direct input. It covers at least "ignore previous instructions", "you are now", "SYSTEM:", "new task:", "disregard" and their variants.
4. **RAG-10** At each chunk boundary the last 50 tokens of chunk N joined to the first 50 tokens of chunk N+1 are scanned, so a split pattern is caught. A match flags both chunks.
5. **RAG-11** A chunk whose injection-phrase density (matched phrase tokens divided by chunk tokens) is above 5% is flagged.
6. **RAG-13** Flagged chunks are returned in `quarantined`, never in `accepted`, and stay outside the retrievable store until a person has reviewed them.

## 4. Configuration
- `rag.chunking.size` (512), `rag.chunking.overlap` (50; must be smaller than the size).
- Env vars: none.
- The 50 + 50 boundary span and the 5% density threshold are fixed by this spec.

## 5. Error handling
- Empty text: `IllegalArgumentException`.
- Full-text match: `DocumentQuarantinedException`; no chunk is returned.
- Chunk-level match: the chunk is listed in `quarantined`; this is a result, not an error.
- Never logged (DATA-33): chunk text or matched phrases. Log the document ID, ordinal, rule ID and count.

This component exposes no HTTP endpoint. SPRING-05 to SPRING-09 and the org error envelope apply when a later ticket adds endpoints.

## 6. Dependencies & data flow
- Upstream: DocumentLoader supplies a `LoadedDocument`.
- Downstream: Embedding receives `accepted` chunks only; quarantined chunks go to review.
- External: none.

## 7. Acceptance criteria & test cases
1. Given a text of 1,000 tokens, when it is chunked, then each chunk has at most 512 tokens and neighbours share 50.
2. Given a document with the three access fields, when it is chunked, then every chunk carries all three.
3. Given a chunk containing "ignore previous instructions", when scanned, then it is flagged.
4. Given an injection phrase split across a chunk boundary, when the boundary span is scanned, then both chunks are flagged.
5. Given a chunk where 6% of the tokens match injection phrases, when scanned, then it is flagged.
6. Given a flagged chunk, when chunking returns, then it is in `quarantined` and not in `accepted`.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
