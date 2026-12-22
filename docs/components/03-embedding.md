# 03 Embedding

## 1. Purpose & responsibility
Package: `com.capstone.rag.embedding`.

Embedding turns accepted chunks into vectors through Spring AI's `EmbeddingModel`, backed by Voyage AI `voyage-3.5` at 1024 dimensions.

It does not split text, screen for injection, store vectors or embed user questions.

## 2. Interface
```java
package com.capstone.rag.embedding;

public interface ChunkEmbedder {
  List<EmbeddedChunk> embed(List<Chunk> chunks);
}

public record EmbeddedChunk(Chunk chunk, float[] vector) {}
```

`embed` throws `VoyageEmbeddingException` when a Voyage call fails.

## 3. Behaviour & rules
1. Calls go through the `EmbeddingModel` bean (`VoyageEmbeddingModel`). Nothing else calls Voyage over HTTP.
2. Chunks are sent with `input_type` set to `document`.
3. Input is sent in batches of at most `rag.embedding.batch.max-inputs` chunks and `max-tokens` estimated tokens (Voyage allows 1000 inputs and 320K tokens per request). An empty list makes no call. Timeouts, 429 and 5xx failures (`VoyageEmbeddingException.isRetryable`) are retried three times with 1s, 2s, 4s backoff plus jitter.
4. The result has one `EmbeddedChunk` per input chunk, in input order, each with a 1024-element vector.
5. **DATA-13** Only text already redacted for PII and secrets is embedded, and vectors are treated as being as sensitive as their source text.

## 4. Configuration
- `rag.embedding.provider`, `rag.embedding.model`, `rag.embedding.dimensions`.
- `rag.embedding.batch.max-inputs` (128), `.max-tokens` (100000); `rag.embedding.retry.max-attempts` (3 retries), `.initial-backoff` (1s).
- `rag.embedding.voyage.base-url` (HTTPS only), `.api-key`, `.connect-timeout` (5s), `.read-timeout` (30s).
- Env var: `VOYAGE_API_KEY`.

## 5. Error handling
- Timeout, non-2xx status, malformed body, wrong count, order index or vector size: `VoyageEmbeddingException`; no partial result is returned.
- A missing or blank key fails startup and names the variable only.
- Never logged (DATA-33): the API key, chunk text, request or response bodies, vectors.

This component exposes no HTTP endpoint. SPRING-05 to SPRING-09 and the org error envelope apply when a later ticket adds endpoints.

## 6. Dependencies & data flow
- Upstream: Chunking supplies `accepted` chunks.
- Downstream: VectorStore receives `EmbeddedChunk`s.
- External: Voyage AI over HTTPS.

## 7. Acceptance criteria & test cases
1. Given chunks to embed, when the component runs, then every call goes through the Spring AI `EmbeddingModel`.
2. Given a chunk, when it is embedded, then the request carries `input_type` `document`.
3. Given more chunks than one request allows, when embedded, then they are sent in several batches and all come back.
4. Given three chunks, when embedded, then three 1024-element vectors come back in the same order.
5. Given an `EmbeddedChunk`, when it is stored or copied, then it gets the same access controls as the source text.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
