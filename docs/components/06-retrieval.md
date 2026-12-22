# 06 Retrieval

## 1. Purpose & responsibility
Package: `com.capstone.rag.retrieval`.

Retrieval finds the chunks that answer a question and that the requester is allowed to see.

It does not build the prompt, call the generation model or change stored chunks.

## 2. Interface
```java
package com.capstone.rag.retrieval;

public interface Retriever {
  RetrievalResult retrieve(RetrievalRequest request);
}

public record RetrievalRequest(
    ScreenedQuestion question, CallerIdentity caller, RetrievalSettings settings) {}

public record RetrievalSettings(int topK, double similarityThreshold) {}

public record RetrievalResult(
    List<RetrievedChunk> chunks, List<ScoredRef> retrieved, List<DroppedRef> dropped) {}

public record RetrievedChunk(Chunk chunk, double score, SourceRef source) {}

public record SourceRef(String documentId, String documentName, Integer page) {}
```

`retrieve` throws `IllegalArgumentException` (missing identity or filter) and `RateLimitExceededException` (HTTP 429 with `Retry-After`). `CallerIdentity` (ID, tenant, clearance, roles) comes from the authenticated API key, never from request input. `page` is null for a format without pages.

## 3. Behaviour & rules
1. **RAG-14** Tenant, sensitivity and role filters are hard constraints inside the vector search call, never a post-filter and never left to the model. A call missing any of them is rejected. The caller sees labels at or below their clearance.
2. **RAG-15** After the search each chunk is re-checked; one above the caller's clearance, or from a document quarantined since ingestion, is dropped. There is no recency rule.
3. **RAG-17** Only chunks whose document has a row in `source_documents` are returned.
4. **RAG-21** A caller may make 30 queries per minute and a tenant 300 per minute. A breach returns 429 before anything is embedded or searched. Counters are fixed one-minute windows in memory, for one instance.
5. **RAG-23** Every query writes a structured audit record: query hash, hashed caller and tenant IDs, chunks retrieved and dropped, filters applied, and chunks injected into context with their source IDs. The `query` package writes it from the `RetrievalResult`.
6. **RAG-24** Audit records are kept 90 days (DATA-03) with the same access controls as security logs.
7. **RAG-25** Each retrieval path has positive and negative evaluation queries, including cross-tenant ones; a single leak fails the run.

## 4. Configuration
- `rag.retrieval.top-k` (5, 1 to 20) and `rag.retrieval.similarity-threshold` (0.75). The caller of the API can't change them.
- `rag.retrieval.rate-limit.per-caller` (30) and `rag.retrieval.rate-limit.per-tenant` (300), per minute; audit retention 90 days.
- Env vars: the datasource variables through VectorStore.

## 5. Error handling
- Missing tenant, clearance or roles: `IllegalArgumentException`; nothing is searched.
- Rate limit exceeded: `RateLimitExceededException` (429); nothing is searched.
- Store or embedding failure: the exception is passed on; no unfiltered fallback.
- Never logged (DATA-33): the raw question, chunk text, raw user or tenant IDs.

This component exposes no HTTP endpoint; `query` maps its exceptions.

## 6. Dependencies & data flow
- Upstream: `query` with an authenticated caller; QueryEmbedding for the vector.
- Downstream: ContextBuilder receives `RetrievedChunk`s; `query` audits the `RetrievalResult`.
- External: VectorStore (PostgreSQL + pgvector); `source_documents` and `quarantined_items`, read only.

## 7. Acceptance criteria & test cases
1. Given a request without roles, when retrieval runs, then it is rejected and no search happens.
2. Given a source quarantined after ingestion, when its chunk matches, then it is dropped.
3. Given a chunk with no source record, when it matches, then it is not returned.
4. Given 30 queries by one user within a minute, when a 31st arrives, then it gets 429; the 301st in a tenant does too.
5. Given any query, when it completes, then one audit record holds the hashes, filters and chunk IDs.
6. Given an audit record older than 90 days, when retention runs, then it is deleted, and before that only security-log readers can read it.
7. Given tenant A and tenant B data, when A asks for B's content, then no B chunk is returned.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
