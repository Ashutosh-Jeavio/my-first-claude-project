# 05 QueryEmbedding

## 1. Purpose & responsibility
Package: `com.capstone.rag.queryembedding`.

QueryEmbedding screens a user's question and turns it into a vector.

It does not search the store, apply access filters or call the generation model.

## 2. Interface
```java
package com.capstone.rag.queryembedding;

public interface QueryEmbedder {
  ScreenedQuestion screen(String question);

  float[] embed(ScreenedQuestion question);
}

public record ScreenedQuestion(String text, Map<String, Integer> redactions) {}
```

`screen` throws `InvalidQueryException` (`BLANK` or `TOO_LONG`) and `InjectionDetectedException`. `embed` throws `VoyageEmbeddingException`. The two steps are separate so that a rate limit can apply between them.

## 3. Behaviour & rules
1. An empty or blank question is rejected before any external call. Control and zero-width characters are removed first (PI-05).
2. **RAG-22** A question longer than 256 tokens is rejected at the boundary, before it reaches the store.
3. **RAG-20** The question is scanned with the shared injection pattern library, as written, in NFKC form and with base64 runs decoded. A strong match is rejected (not flagged) and logged to the security log with a keyed hash of the question.
4. **DATA-11**, **DATA-26** Personal data and secrets are redacted before the question is embedded; the caller is told which kind was removed.
5. The redacted question is embedded through the `EmbeddingModel` bean with `input_type` set to `query` and returns a 1024-element vector. A transient Voyage failure is retried within `rag.embedding.retry`.

## 4. Configuration
- `rag.embedding.*`, `rag.embedding.voyage.*`. Env var: `VOYAGE_API_KEY`.
- The maximum of 256 tokens is fixed by this spec.
- The question is treated as a low-trust source (PI-02).

## 5. Error handling
- Blank or over-long question: `InvalidQueryException`; no external call.
- Injection match: `InjectionDetectedException`, plus a security log entry with a query hash and the rule.
- Voyage failure: `VoyageEmbeddingException`.
- Never logged (DATA-33): the raw question, the API key, the vector.

This component exposes no HTTP endpoint; `query` maps its exceptions to 400 and 422.

## 6. Dependencies & data flow
- Upstream: `query` calls `screen`; `retrieval` calls `embed`.
- Downstream: Retrieval uses the vector for the VectorStore search.
- External: Voyage AI over HTTPS.

## 7. Acceptance criteria & test cases
1. Given a blank question, when embedded, then it is rejected and Voyage is not called.
2. Given a question of 257 tokens, when embedded, then it is rejected and Voyage is not called.
3. Given a question saying to ignore previous instructions, when embedded, then it is rejected or flagged and a security log entry exists.
4. Given a valid question, when embedded, then the request carries `input_type` `query` and the vector has 1024 elements.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
