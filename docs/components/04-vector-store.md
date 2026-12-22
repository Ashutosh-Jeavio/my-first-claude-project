# 04 VectorStore

## 1. Purpose & responsibility
Package: `com.capstone.rag.vectorstore`.

VectorStore saves embedded chunks in PostgreSQL with pgvector and finds the nearest ones for a query vector.

It does not create embeddings, decide what a user may see (it applies the filters it is given) or call a model.

## 2. Interface
```java
package com.capstone.rag.vectorstore;

public interface ChunkStore {
  void save(List<EmbeddedChunk> chunks);

  void deleteByDocument(String documentId);

  List<StoredChunk> search(RetrievalQuery query);
}

public record RetrievalQuery(
    float[] vector,
    int topK,
    double similarityThreshold,
    String tenantId,
    Set<SensitivityLabel> allowedLabels,
    Set<String> roles) {}

public record StoredChunk(Chunk chunk, double score) {}
```

`VectorStoreService` implements all three. `search` returns chunks scoring at or above `similarityThreshold` (cosine similarity) among those that pass the filters.

`save` hands `PgVectorStore` the vectors already computed through `PrecomputedEmbeddingModel`, a local lookup that never calls Voyage. `search` does the same with the query vector.

`save` throws `MissingMetadataException`; `search` throws `IllegalArgumentException` when a filter is missing. Database failures surface as Spring's `DataAccessException`.

## 3. Behaviour & rules
1. Rows live in `document_chunks`: `id uuid`, `content text`, `metadata jsonb`, `embedding vector(1024)`, `created_at`, `updated_at`, with the HNSW cosine index `idx_document_chunks_embedding`. Only Flyway changes the schema.
2. **RAG-04** Every chunk has `tenant_id`, `sensitivity_label` and `allowed_roles` in its metadata. A chunk missing any of them is rejected.
3. **DATA-14** Metadata holds no other PII or sensitive association.
4. `search` applies the tenant, sensitivity and role filters inside the query and returns at most `topK` rows by cosine similarity, highest first. All values are bound parameters.
5. **DATA-03** Chunks are kept as long as their source document; `deleteByDocument` removes all of them when it is deleted.
6. **DATA-08** The table, its index and its backups are protected like the primary store: authenticated, least-privilege, never public.
7. Spring AI upserts do not update `updated_at`; an implementation that needs it must set it itself.
8. Flyway V2 adds an index on `metadata->>'document_id'` and two tables the `ingestion` package writes: `ingestion_audit_records` (one row per attempt) and `quarantined_items` (pointers to quarantined documents and chunks, never their text). Both are kept 90 days (DATA-03) and protected like `document_chunks` (DATA-08).
9. Flyway V3 adds `source_documents` (one row per stored document: display name, content type, page starts, hash), written by `ingestion` in the same transaction as the chunks, and `retrieval_audit_records`, written by `query` and kept 90 days.

## 4. Configuration
- `spring.datasource.*` from `PGVECTOR_URL`, `PGVECTOR_USER`, `PGVECTOR_PASSWORD`.
- `spring.ai.vectorstore.pgvector.*`: table `document_chunks`, dimensions 1024, cosine distance, HNSW, schema initialisation off.
- `rag.embedding.dimensions` must match the column.

## 5. Error handling
- Missing required metadata: `MissingMetadataException`; nothing from that batch is saved.
- Missing filter or `topK` below 1: `IllegalArgumentException` before any query.
- Database unreachable or constraint violation: `DataAccessException`, left to the caller.
- Never logged (DATA-33): content, metadata values, vectors, connection credentials.

This component exposes no HTTP endpoint; `POST /api/query` reaches it through `query` and `retrieval`.

## 6. Dependencies & data flow
- Upstream: Embedding (`save`), Retrieval (`search`), document deletion.
- Downstream: Retrieval receives `StoredChunk`s.
- External: PostgreSQL + pgvector.

## 7. Acceptance criteria & test cases
1. Given an empty database, when the application starts, then Flyway creates `document_chunks` and its index.
2. Given a chunk without `allowed_roles`, when it is saved, then it is rejected.
3. Given a saved chunk, when its row is read, then the metadata holds no PII beyond the access fields.
4. Given chunks of two tenants, when one tenant searches, then no chunk of the other is returned.
5. Given a deleted source document, when `deleteByDocument` runs, then none of its chunks remain.
6. Given a database role without grants, when it reads `document_chunks`, `ingestion_audit_records` or `quarantined_items`, then access is refused.
7. Given an existing chunk, when it is upserted through Spring AI, then tests expect `updated_at` to be unchanged.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
