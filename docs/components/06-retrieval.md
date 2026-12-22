# 06 Retrieval

## 1. Purpose & responsibility
Package: `com.capstone.rag.retrieval`.

Retrieval finds the chunks that answer a question and that the requester is allowed to see.

It does not build the prompt, call the generation model or change stored chunks.

## 2. Interface
```java
package com.capstone.rag.retrieval;

public interface Retriever {
  List<RetrievedChunk> retrieve(RetrievalRequest request);
}

public record RetrievalRequest(
    String question, String userId, String tenantId, String clearance, Set<String> roles,
    int topK) {}

public record RetrievedChunk(Chunk chunk, double score, String sourceRecordId) {}
```

`retrieve` throws `IllegalArgumentException` (missing identity or filter) and `RateLimitExceededException` (HTTP 429 once endpoints exist). Identity, clearance and roles come from the verified session, never from request input.

## 3. Behaviour & rules
1. **RAG-14** Tenant, sensitivity and role filters are hard constraints inside the vector search call, never a post-filter and never left to the model. A call missing any of them is rejected.
2. **RAG-15** After the search each chunk is re-checked; one above the requester's clearance, from a source downgraded or quarantined since ingestion, or outside a recency rule is dropped.
3. **RAG-17** Only chunks that map to an existing, logged, non-quarantined source record are returned.
4. **RAG-21** A user may make 30 queries per minute and a tenant 300 per minute. A breach returns 429.
5. **RAG-23** Every query writes a structured audit record: query hash, hashed user and tenant IDs, chunks retrieved, filters applied, and chunks injected into context with their source IDs.
6. **RAG-24** Audit records are kept 90 days (DATA-03) with the same access controls as security logs.
7. **RAG-25** Each retrieval path has positive and negative evaluation queries, including cross-tenant ones; a single leak fails the run.

## 4. Configuration
- `rag.*` keys: none of its own. Env vars: the datasource variables through VectorStore.
- Limits fixed by this spec: 30 per user and 300 per tenant each minute; audit retention 90 days.
- `topK` is chosen by the caller and must be at least 1.

## 5. Error handling
- Missing tenant, clearance or roles: `IllegalArgumentException`; nothing is searched.
- Rate limit exceeded: `RateLimitExceededException` (429); nothing is searched.
- Store or embedding failure: the exception is passed on; no unfiltered fallback.
- Never logged (DATA-33): the raw question, chunk text, raw user or tenant IDs.

This component exposes no HTTP endpoint. SPRING-05 to SPRING-09 and the org error envelope apply when a later ticket adds endpoints.

## 6. Dependencies & data flow
- Upstream: a caller with a verified identity; QueryEmbedding for the vector.
- Downstream: ContextBuilder receives `RetrievedChunk`s.
- External: VectorStore (PostgreSQL + pgvector); the audit log.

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
