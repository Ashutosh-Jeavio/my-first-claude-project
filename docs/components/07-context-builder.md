# 07 ContextBuilder

## 1. Purpose & responsibility
Package: `com.capstone.rag.contextbuilder`.

ContextBuilder turns retrieved chunks into the delimited, screened context given to the model.

It does not search, call a model or write instructions from chunk text.

## 2. Interface
```java
package com.capstone.rag.contextbuilder;

public interface ContextAssembler {
  BuiltContext build(List<RetrievedChunk> chunks, ContextPolicy policy);
}

public record ContextPolicy(int maxContextTokens) {}

public record BuiltContext(List<ContextEntry> entries, String dataBlock, int tokenCount) {}

public record ContextEntry(
    int number, String chunkId, String documentId, String documentName, Integer page) {}
```

Each line of `dataBlock` reads `[n] text - Source: name, page p` (without `, page p` for a format without pages), inside `<context>` and `</context>`. `build` throws `IllegalArgumentException` when `maxContextTokens` is below 1 or above 8,000.

## 3. Behaviour & rules
1. **RAG-16** The final candidate chunks are rescanned for injection patterns immediately before they enter the context. A strong match in a low-trust source drops the chunk, and every chunk is low trust.
2. **DATA-12** Chunks are scanned for PII and secrets and redacted with typed markers before they enter the context.
3. **PI-13** The chunks sit in one delimited data block that the system prompt declares to be data. Delimiter sequences inside text and names are escaped, and line breaks are collapsed so a chunk stays one numbered line.
4. **PI-12** Chunk text is never concatenated or interpolated into instruction text; it stays in its data block.
5. **PI-17** The context holds at most 8,000 tokens per turn. Chunks are added by score while they fit; the first that doesn't ends the context.
6. **PI-02** Trust tiers: retrieved chunks low, user query low, system config medium. Low-trust text is screened at the stricter threshold.

## 4. Configuration
- `rag.generation.max-context-tokens` (8,000 at most), passed in as `ContextPolicy.maxContextTokens`.
- Env vars: none.
- Trust tiers are fixed by this spec.

## 5. Error handling
- Invalid policy: `IllegalArgumentException`.
- No chunk, or every chunk dropped: an empty `BuiltContext` with `tokenCount` 0, not an error.
- Never logged (DATA-33): chunk text or redacted values. Log counts and rule IDs.

This component exposes no HTTP endpoint.

## 6. Dependencies & data flow
- Upstream: Retrieval supplies `RetrievedChunk`s.
- Downstream: Generation receives a `BuiltContext`.
- External: none.

## 7. Acceptance criteria & test cases
1. Given a retrieved chunk carrying an injection phrase, when the context is built, then it is left out.
2. Given a chunk holding an API key, when the context is built, then the key is replaced by a marker.
3. Given a chunk containing the closing delimiter, when wrapped, then the delimiter is escaped and the block stays closed.
4. Given chunk text, when the prompt is assembled, then none of it appears in the instruction text.
5. Given chunks totalling more than 8,000 tokens, when built, then `tokenCount` is at most 8,000.
6. Given the screening configuration, when thresholds are read, then retrieved chunks and queries are low trust and system config medium.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
