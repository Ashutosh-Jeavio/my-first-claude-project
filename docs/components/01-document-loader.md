# 01 DocumentLoader

## 1. Purpose & responsibility
Package: `com.capstone.rag.documentloader`.

DocumentLoader reads one document from an allowlisted source and returns its plain text and metadata.

It does not split text, create embeddings, store anything retrievable or call a model. It does not crawl or schedule.

## 2. Interface
```java
package com.capstone.rag.documentloader;

public interface DocumentLoader {
  LoadedDocument load(DocumentSource source);
}

public record DocumentSource(String connectorId, URI uri, String checksum) {}

public record LoadedDocument(
    String documentId,
    String text,
    Map<String, Object> metadata,
    LoadReport report,
    String displayName,
    List<Integer> pageStarts) {}

public record LoadReport(
    String documentHash,
    String contentType,
    Map<String, Integer> redactions,
    List<String> rulesChecked) {}
```

`checksum` is null when the source provides none, otherwise `sha256:<64 lowercase hex>`. The document ID is the SHA-256 of the connector ID and the path relative to the connector root. `metadata` holds `connector_id`, `tenant_id`, `sensitivity_label` and `allowed_roles`. `displayName` is the file name without folders, redacted; a strong injection match in it quarantines the document as `INJECTION_IN_METADATA`. `pageStarts` holds the offset in `text` where each PDF page or PPTX slide starts, and is empty for DOCX and HTML. The `ingestion` package stores both in `source_documents`. `DocumentLoaderService` is the implementation. `load` throws `SourceRejectedException` (source or checksum not accepted), `ExtractionFailedException` (no usable text) and `DocumentQuarantinedException` (hidden text or an injection pattern found).

## 3. Behaviour & rules
1. **RAG-01** Only connectors on an explicit allowlist are ingested. Every source, internal ones included, is untrusted until listed. Externally supplied embeddings or vector stores are checked (source, checksum) and their content scanned before use.
2. **RAG-02** The document's source identity must match the connector's declared origin, and its checksum must match when the source provides one.
3. **RAG-03** Text is extracted with Tika through Spring AI's `TikaDocumentReader`. Binary artifacts are stripped, the encoding is normalised, and a document that fails extraction is rejected. External entities and embedded scripts are never resolved or executed.
4. **RAG-04** The loader attaches `tenant_id`, `sensitivity_label` and `allowed_roles` from the connector to the metadata. A document without all three is rejected.
5. **RAG-07** Metadata fields (title, author, description, keywords, comments) are scanned with the same injection pattern library as body text.
6. **RAG-08** Hidden text is detected and scanned: zero-width codepoints (U+200B, U+200C, U+FEFF), white-on-white and size-0 text, HTML comments, style-hidden HTML or PDF text and the PDF metadata layer. A document with hidden text is quarantined. Limits: white text stands in for white-on-white; stylesheets and Word styles are not resolved; the PDF metadata layer is scanned, not treated as hidden text.
7. **DATA-13** PII and secrets are detected and replaced with typed markers (for example `[REDACTED:EMAIL]`) before the text is handed to Chunking.
8. **RAG-05** Every document gets an ingestion audit record: source connector ID, document hash, scan results and ingestion decision, including rejected and quarantined documents. The `ingestion` package writes exactly one per attempt, from the `LoadReport` and the exception's reason code.
9. Files must be `pdf`, `docx`, `pptx`, `html` or `htm`, and the content type Tika detects must match the extension. Only local `file:` URIs inside the connector root are read.

## 4. Configuration
- `rag.ingestion.connectors[]`: `id`, `root`, `tenant-id`, `sensitivity-label` (`public` < `internal` < `confidential` < `restricted`), `allowed-roles`. Empty by default, so nothing is ingested. This is the allowlist.
- `rag.ingestion.max-file-size` (25MB, checked before extraction), `rag.ingestion.max-extracted-chars` (5000000; extraction stops there and the document is rejected as `EXTRACTION_FAILED`), `rag.ingestion.max-batch-size` (50; a bigger batch is refused whole).
- `rag.ingestion.retention.period` (90d), `rag.ingestion.retention.cron`. `rag.screening.phone-default-region` (`IN`). Env vars: none.
- Ingestion audit records are kept 90 days (DATA-03).

## 5. Error handling
- Source not allowlisted, identity or checksum mismatch: `SourceRejectedException`; audit decision `rejected`.
- Extraction fails or yields no text: `ExtractionFailedException`; audit decision `rejected`.
- Hidden text or injection pattern: `DocumentQuarantinedException`; the document stays outside the retrievable store until a person reviews it.
- Reason codes: `CONNECTOR_NOT_ALLOWED`, `OUTSIDE_CONNECTOR_ROOT`, `FILE_NOT_FOUND`, `FILE_TOO_LARGE`, `CHECKSUM_MISMATCH`, `UNSUPPORTED_TYPE`, `TYPE_MISMATCH`, `EXTRACTION_FAILED`, `EMPTY_TEXT`, `HIDDEN_TEXT`, `INJECTION_IN_METADATA`.
- Never logged (DATA-33): document text, extracted metadata values, redacted values, credentials of a source.

This component exposes no HTTP endpoint. SPRING-05 to SPRING-09 and the org error envelope apply when a later ticket adds endpoints.

## 6. Dependencies & data flow
- Upstream: allowlisted document sources.
- Downstream: Chunking receives a `LoadedDocument`.
- External: Apache Tika (in process); the audit log.

## 7. Acceptance criteria & test cases
1. Given a connector that is not allowlisted, when a document is loaded, then it is rejected and nothing is returned.
2. Given a source checksum that does not match the content, when it is loaded, then `SourceRejectedException` is thrown.
3. Given a corrupt PDF, when it is loaded, then `ExtractionFailedException` is thrown and the audit record says rejected.
4. Given a connector with no `tenant_id`, when a document is loaded, then it is rejected.
5. Given a PDF whose title says to ignore previous instructions, when it is loaded, then it is quarantined.
6. Given a document with zero-width characters hiding an instruction, when it is loaded, then it is quarantined.
7. Given text with an email address, when it is loaded, then the returned text holds `[REDACTED:EMAIL]` instead.
8. Given any load attempt, when it finishes, then exactly one audit record exists with the hash, scan results and decision.

## Cross-review
- Author pair:
- Reviewer pair:
- Date:
- Outcome: (approved / changes requested)
- Notes:
