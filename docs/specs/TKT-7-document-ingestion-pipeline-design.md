# Document ingestion pipeline (load, chunk, embed, store): design

## Summary for product

**What the customer can do**
- Here the "customer" is the knowledge-base admin. Their documents (PDF, Word, PowerPoint and web pages) can be taken in, split into passages, turned into searchable form and stored, so a later feature can answer questions from them.
- A document can be taken in again after it changes. Its old passages are replaced, never doubled.
- Developers get two new helper checks. One shows every stored passage of a document. The other runs one named group of automated tests and reports pass or fail.

**What they'll see**
- In this ticket nothing has a screen or a web address yet. The intake runs from inside the system and from the automated tests.
- The existing database check now shows how many passages are stored after a document is taken in. A 10-page PDF gives the expected number.
- Every document that is tried leaves exactly one record of what happened: accepted, rejected, set aside for review, or failed.

**Rules and limits**
- Only documents from approved sources are taken in. Each source says which team (tenant) owns its documents, how sensitive they are, and which roles may see them. Every stored passage carries these three facts. With no approved source set up, nothing is taken in.
- Files over 25 MB are refused. At most 50 files go in one run, and a bigger run is refused as a whole.
- A file that can't be read, or whose real type doesn't match its name, is skipped and recorded, and the rest of the run carries on.
- Documents are screened before storage:
  - A document with hidden text, or with instructions aimed at the AI in its text or its details (title, author and so on), is set aside for a person to review. It is not stored for search.
  - A passage that looks like it carries such instructions is set aside on its own. The rest of the document is stored.
  - Ordinary hidden text counts too, for example comments inside a web page. Such documents are set aside.
- Personal data and secrets are removed before storage and replaced with a label saying what was there (for example an email address, a card number, an Aadhaar number). Covered: email addresses, phone numbers, card numbers, US social security numbers, Indian Aadhaar, PAN and passport numbers, and passwords or keys.
- Passages are 512 word-pieces long, with 50 shared between neighbours. Both values can be changed in the settings.
- Records of what happened, and records of what was set aside, are deleted after 90 days. Set-aside records point to the original file and never hold its text.
- Document content is never written to the system's logs.

**Not included**
- A screen or web address for uploading documents (a later module).
- Searching and answering questions.
- A screen for reviewing set-aside documents.
- Quality evaluation.

**Decisions that affect the product**
- All the screening the project's own plans and the company's security rules ask for is built now, not later. That makes this ticket about twice the size it first looked.
- Documents can only be taken in by the system itself and its tests in this ticket. Admins wait for the upload feature to do it themselves.
- Size and run limits are 25 MB per file and 50 files per run.
- Set-aside records hold only where the document came from and why it was set aside, never its text, and are kept 90 days.
- Indian identity numbers are recognised as personal data from the start.
- If a document that is already stored is taken in again and now gets set aside, its old passages are removed so they can't be found. If it is refused or fails, the old passages stay.

## Context

TKT-6 (merged as `b7ac6cb`) built the foundation:
- the architecture;
- eight component specs, `docs/components/01`–`08`;
- a Spring Boot 3.5 / Spring AI 1.1.8 project with the `VoyageEmbeddingModel` adapter;
- Flyway V1 with `document_chunks`;
- three read-only developer tools.

None of the components' logic exists yet. This ticket builds the ingestion half: DocumentLoader, Chunking, Embedding and VectorStore (write side), wired into one pipeline, plus the tools `inspect_chunks` and `run_ingestion_test` and an end-to-end integration test.

**Project Context.** The repo documents its own rules, and they take precedence over the org conventions:
- root `CLAUDE.md` gives the stack, the invariants, the module map and the chunking defaults;
- each package's `CLAUDE.md` gives its allowed and forbidden dependencies and its security rules;
- `docs/components/01`–`04` are the approved specs for the four parts.

**The ticket and the specs disagree, and the human settled it** (see Decisions):
- The ticket lists four services but none of the specs' security gates:
  - allowlist and identity/checksum checks (RAG-01, RAG-02);
  - access tags (RAG-04);
  - audit (RAG-05);
  - injection scans (RAG-06, 07, 10, 11);
  - hidden text (RAG-08);
  - quarantine (RAG-13);
  - redaction (DATA-13).

  The specs and the org security conventions require them. They are built in full.
- The ticket wants character offsets on chunks. Spec 02's `Chunk` has none, so they are added to the spec.
- The ticket names `DocumentLoaderService`, `ChunkingService`, `EmbeddingService` and `VectorStoreService`. The specs name the interfaces `DocumentLoader`, `Chunker`, `ChunkEmbedder` and `ChunkStore`. Both are kept: the interfaces come from the specs, the implementation classes take the ticket's names.
- The ticket asks for a "java-review.md skill review". No such skill exists. The pipeline's standard review stage (code, security, schema reviewers) covers the four services instead.
- AC8 runs `mvn verify -P integration`, and no `integration` profile exists yet. This ticket adds it.

The repo is existing code, so no org stack file applies (H-14). Its `CLAUDE.md` still references SPRING-05..09 for future endpoints, and this ticket adds none.

## Repos

| Order | Repo | What changes |
|---|---|---|
| 1 | my-first-claude-project | Ingestion code (documentloader, chunking, embedding, vectorstore, new ingestion and screening packages), Flyway V2, two tools, `integration` Maven profile, tests, updated specs 01–04 and CLAUDE.md files. Docs repo. |

## Decisions made during design

| # | Decision | Chosen | Why / notes |
|---|---|---|---|
| D1 | Security gates from specs 01/02 | Built in full in this ticket | Human's choice. The specs and RAG-01..08, RAG-13, DATA-13 require them. Roughly doubles the ticket. |
| D2 | java-review.md | Not created. The standard review stage covers the services. | Human's choice. The skill doesn't exist. |
| D3 | Approach | Spec interfaces with ticket-named implementations. A new `ingestion` package orchestrates. A new shared `screening` package. Our own JTokkit chunker. A transactional replace through PgVectorStore. Flyway V2. | Human accepted. Spring AI's ETL chain and `TokenTextSplitter` can't give exact overlap or offsets, and have no place for the quarantine split. External PII services would send documents off the machine. |
| D4 | Trigger | `IngestionService` Spring bean only, driven by tests | Human's choice. REST is module 15. |
| D5 | Limits | `rag.ingestion.max-file-size: 25MB` (checked before Tika). `rag.ingestion.max-batch-size: 50` (a bigger batch is refused whole). | Human's choice. Answers the ticket's open question. |
| D6 | Quarantine content and retention (RAG-13, DATA-03) | Pointers only, no text. Kept 90 days. | Human's choice. |
| D7 | Audit retention (DATA-03) | 90 days | TKT-6 D14 already set this. |
| D8 | Chunk retention (DATA-03) | Life of the source document | TKT-6 D14. `deleteByDocument` exists. Nothing in this ticket triggers source deletion. |
| D9 | PII markets (DATA-15) | Email, phone, credit card (Luhn), US SSN, India: Aadhaar (Verhoeff), PAN, Indian passport | Human's choice. |
| D10 | RAG-10, RAG-11 values | Boundary span is the last 50 + first 50 tokens. Density threshold 5%. | TKT-6 D11, already in spec 02. |
| D11 | Sources | `rag.ingestion.connectors[]`: local-folder connectors with `id`, `root`, `tenant-id`, `sensitivity-label`, `allowed-roles`. Empty by default. | Human accepted (part 1). This is the allowlist spec 01 §4 leaves to this ticket. |
| D12 | Sensitivity labels | `public` < `internal` < `confidential` < `restricted` | Human accepted (part 1). Retrieval's `maxSensitivity` compares against this order. |
| D13 | Document ID | Lowercase hex SHA-256 of `connectorId + "\n" + path relative to the connector root` (forward slashes) | Human accepted. A stable ID is what makes re-ingestion idempotent. SHA-256 per CRY-01. |
| D14 | Chunk ID | UUID from the first 16 bytes of SHA-256(`documentId + ":" + chunkIndex`), with the version nibble set to 8 and the RFC 4122 variant bits | Human accepted. Deterministic, never MD5 (CRY-02). |
| D15 | Hidden text | Any hidden text quarantines the whole document, HTML comments included | Spec 01 rule 6 and RAG-08 as written. Human accepted the heads-up. |
| D16 | Injection library tiers | **Strong** signatures (the RAG-06 list and variants): any match flags. **Weak** signal phrases: counted only for the RAG-11 density. | Design call. Makes RAG-06 and RAG-11 distinct rules. |
| D17 | Re-ingestion outcomes | Quarantined: old chunks deleted in the same transaction. Rejected or failed: old chunks untouched. | Design call, human accepted. Stale content can't stay searchable after its new version is flagged. |
| D18 | Embedding batches and retries | Up to 128 inputs and 100,000 estimated tokens per request (`rag.embedding.batch.*`). Timeouts, 429 and 5xx retried 3 times with 1s, 2s, 4s backoff plus jitter. | Human accepted. The plan confirms Voyage `voyage-3.5`'s per-request limits are higher. Retry per the error-handling conventions. |
| D19 | Precomputed vectors into PgVectorStore | A `PrecomputedEmbeddingModel` adapter returns the vectors `ChunkEmbedder` already produced. It never calls Voyage. | Human accepted. If PgVectorStore 1.1.8's add path can't take them this way, the plan stops and raises a design question. No silent switch to raw JDBC inserts. |
| D20 | Who writes the audit record | `ingestion` writes exactly one audit row per document attempt, in its own transaction, using the scan results the loader and chunker return | Design call. One writer guarantees "exactly one record" (spec 01 AC8). Spec 01 is updated to say so. |
| D21 | Redaction event logging (DATA-34) | Counts per entity type go only into the audit record's `scan_results`. Values are never logged anywhere. | Design call. The audit table is the restricted security record. |
| D22 | ChunkStore scope | This ticket implements `save` and `deleteByDocument`. `search` (and spec 04 AC4, tenant isolation) arrive with the Retrieval ticket. | Design call. Query and retrieval are out of scope. Spec 04 notes it. |
| D23 | `integration` Maven profile | Failsafe `*IT` tests run only under `-P integration`. Plain `./mvnw verify` runs unit tests and needs no Docker. | Human accepted (part 3). Makes AC8's command literal. CLAUDE.md is updated. |
| D24 | Phone detection | Google `libphonenumber` (Apache-2.0) `findNumbers` at VALID leniency. Default region `IN` (`rag.screening.phone-default-region`). | Design call. DATA-15 asks for validated international formats. The plan checks the licence and advisories (OSS). |
| D25 | Parsers used directly | PDFBox, Apache POI (ooxml) and jsoup, already present through Tika, are declared directly in the pom | OSS-11. The plan checks versions and licences. |
| D26 | Persistence style for the new tables | `JdbcTemplate` with bound parameters, no JPA entities | Design call. Matches the existing code. `ddl-auto: validate` is unaffected. |

## Architecture

```mermaid
flowchart LR
  SRC[/Allowlisted folder connector/] --> IS
  subgraph ingestion
    IS[IngestionService<br/>batch ≤ 50] --> DW[DocumentWriter<br/>@Transactional]
    IS --> AU[(ingestion_audit_records)]
    RJ[RetentionPurgeJob<br/>daily, 90 days] --> AU
    RJ --> QI
  end
  IS --> DL[DocumentLoaderService<br/>Tika, checks, hidden text, redaction]
  DL --> CH[ChunkingService<br/>512 / 50, offsets, scans]
  CH -- accepted --> EM[EmbeddingService<br/>batches, retries]
  EM --> DW
  CH -- quarantined --> DW
  DW --> VS[VectorStoreService<br/>PgVectorStore]
  VS --> DC[(document_chunks)]
  DW --> QI[(quarantined_items)]
  DL -. uses .-> SC[screening<br/>patterns · hidden text · redactor]
  CH -. uses .-> SC
  EM -. Spring AI EmbeddingModel .-> VOY[[Voyage AI]]
```

Package dependencies (each package's `CLAUDE.md` is updated to match):
- `ingestion` → `documentloader`, `chunking`, `embedding`, `vectorstore`, `screening`, `config`. Nothing else depends on `ingestion`.
- `documentloader` → `screening`, `config`, Tika, PDFBox, POI, jsoup.
- `chunking` → `documentloader` types, `screening`, `config`, JTokkit.
- `embedding` → `chunking` types, Spring AI `EmbeddingModel`, `config`.
- `vectorstore` → `embedding` and `chunking` types, `config`, Spring AI `PgVectorStore`, `JdbcTemplate`.
- `screening` → `config`, `libphonenumber`, jsoup, PDFBox, POI and JTokkit. It never imports another component package.

## Components

### config
- **`IngestionProperties`** (`@ConfigurationProperties("rag.ingestion")`, `@Validated` record):
  - `maxFileSize` (`DataSize`, 25MB);
  - `maxBatchSize` (int ≥ 1, 50);
  - `connectors` (list, may be empty). Each connector has: `id` (not blank, unique), `root` (not blank), `tenantId` (not blank), `sensitivityLabel` (enum `SensitivityLabel`: PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED), `allowedRoles` (non-empty set of non-blank strings);
  - `retention.period` (`Duration`, 90d), `retention.cron` (`0 30 3 * * *`).
- **`RagProperties.Embedding`** gains `batch.maxInputs` (128) and `batch.maxTokens` (100000), plus `retry.maxAttempts` (3) and `retry.initialBackoff` (1s).
- **`ScreeningProperties`** (`rag.screening`): `phoneDefaultRegion` (`IN`).
- `application.yml` gets these defaults and no connectors. A blank or invalid value fails startup, naming the property, never its value.

### screening (new package, with CLAUDE.md)
- **`TextNormalizer`** (PI-04, PI-05): for matching only. It decodes percent-encoding and HTML entities, applies NFC, lowercases, collapses whitespace and removes zero-width and control codepoints. It never changes stored text.
- **`InjectionPatternLibrary`**: one versioned module (`VERSION = "1"`), grouped by category: `instruction_override`, `role_hijack`, `system_marker`, `task_injection`, `delimiter_attack`.
  - **Strong** signatures cover at least "ignore previous instructions", "you are now", "SYSTEM:", "new task:", "disregard" and their variants (D16).
  - **Weak** signal phrases are kept separately and feed the density count only.
- **`InjectionScanner`**: `ScanResult scan(String text)` gives the strong matches (rule `RAG-06`, categories, count) and `weakTokenCount`. It returns counts and categories only, never the matched text.
- **`HiddenTextDetector`**: `HiddenTextResult detect(byte[] content, DocumentFormat format)`. It picks the per-format detector below, and also checks the extracted text and the metadata for zero-width codepoints U+200B, U+200C and U+FEFF.
  - **`HtmlHiddenTextDetector`** (jsoup): comments; elements with the `hidden` attribute; inline style `display:none`, `visibility:hidden`, `font-size:0` (any unit), or white text (`#fff`, `#ffffff`, `white`, `rgb(255,255,255)`).
  - **`PdfHiddenTextDetector`** (PDFBox): text with rendering mode 3 (invisible), effective font size below 1 pt, or a white non-stroking colour. The info dictionary and the XMP metadata stream are extracted for scanning.
  - **`DocxHiddenTextDetector`** (POI XWPF): runs with `vanish`, white colour, or size 0. Comments.
  - **`PptxHiddenTextDetector`** (POI XSLF): runs with white colour or size 0. Hidden slides.

  The result says whether hidden text was found, which kinds were found, and the hidden text itself. The loader scans that text with `InjectionScanner` (RAG-08), then discards it. "White on white" is approximated as white text. Stylesheet-based hiding isn't resolved. Both limits are noted in spec 01.
- **`SensitiveDataRedactor`** (DATA-13, 15, 23, 25): `RedactionResult redact(String text)` returns the redacted text and the counts per type. Markers:
  - `[REDACTED:EMAIL]`;
  - `[REDACTED:PHONE]` (libphonenumber, D24);
  - `[REDACTED:CREDIT_CARD]` (13–19 digits, Luhn-checked);
  - `[REDACTED:SSN]`;
  - `[REDACTED:AADHAAR]` (12 digits, first digit 2–9, optional 4-4-4 spaces or hyphens, Verhoeff-checked);
  - `[REDACTED:PAN]` (`[A-Z]{5}[0-9]{4}[A-Z]`);
  - `[REDACTED:PASSPORT]` (Indian format: a letter, then 7 digits);
  - `[REDACTED:SECRET]`: `sk-`, `ghp_`, `AKIA`, `Bearer ` tokens, JWTs, PEM private-key blocks, connection strings with credentials, and values of more than 4 bits/char entropy over 20+ characters in `key=value` or `key: value` patterns. Also card security codes: 3 or 4 digits labelled CVV, CVV2, CVC or "security code".
- **`DocumentQuarantinedException`**: lives here because both the loader and the chunker throw it. It carries rule IDs and a reason code, never text.

### documentloader
- **Interface** (spec 01, updated):
  ```java
  public interface DocumentLoader { LoadedDocument load(DocumentSource source); }
  public record DocumentSource(String connectorId, URI uri, String checksum) {}
  public record LoadedDocument(String documentId, String text, Map<String, Object> metadata, LoadReport report) {}
  public record LoadReport(String documentHash, String contentType, Map<String, Integer> redactions, List<String> rulesChecked) {}
  ```
  `checksum` is `null` or `sha256:<64 lowercase hex>`. `metadata` holds `connector_id`, `tenant_id`, `sensitivity_label` and `allowed_roles` only.
- **`DocumentLoaderService`** runs these steps in order. The first failure throws.
  1. Connector lookup. An unknown ID → `SourceRejectedException(CONNECTOR_NOT_ALLOWED)`.
  2. The URI must be `file:`. `Path.toRealPath()` must start with the connector root's real path, else `OUTSIDE_CONNECTOR_ROOT`. A missing file → `FILE_NOT_FOUND`.
  3. Size check before reading. Over the limit → `FILE_TOO_LARGE`.
  4. Read the bytes and compute the SHA-256 `documentHash`. A checksum mismatch → `CHECKSUM_MISMATCH`.
  5. Format check. The extension must be `pdf`, `docx`, `pptx`, `html` or `htm`, else `UNSUPPORTED_TYPE`. Tika detection must give the matching MIME type (`application/pdf`, the OOXML word/presentation types, `text/html` or `application/xhtml+xml`), else `TYPE_MISMATCH`.
  6. Extract with Spring AI `TikaDocumentReader` over the bytes. A parser exception → `ExtractionFailedException(EXTRACTION_FAILED)`. Normalise to NFC, remove control characters (keeping `\n` and `\t`), NUL and U+FFFD. Blank text → `ExtractionFailedException(EMPTY_TEXT)`.
  7. Hidden text check (RAG-08). If any is found → `DocumentQuarantinedException(HIDDEN_TEXT)`, with rule `RAG-08`, plus `RAG-06` if the hidden text matched.
  8. Metadata scan (RAG-07) of the title, author, description, keywords and comments fields from Tika's metadata (the plan maps the exact keys). A strong match → `DocumentQuarantinedException(INJECTION_IN_METADATA)`. These values are never returned or stored.
  9. Redaction (DATA-13), then build the `LoadedDocument`. Every exception carries the reason code and, when known, the `documentHash`.

### chunking
- **Interface** (spec 02, updated):
  ```java
  public interface Chunker { ChunkingResult chunk(LoadedDocument document); }
  public record Chunk(String chunkId, String documentId, int ordinal, int startOffset, int endOffset, String text, Map<String, Object> metadata) {}
  public record QuarantinedChunk(Chunk chunk, Set<String> ruleIds) {}
  public record ChunkingResult(List<Chunk> accepted, List<QuarantinedChunk> quarantined) {}
  ```
- **`ChunkingService`**:
  1. Full-text scan (RAG-06). A strong match → `DocumentQuarantinedException(INJECTION_IN_TEXT)`, and no chunks are returned.
  2. Tokenise with JTokkit (`JTokkitTokenCountEstimator`'s encoding, CL100K_BASE). Windows of `size` tokens, step `size − overlap`.
  3. Offsets are character positions `[startOffset, endOffset)` in the redacted text, and `text == documentText.substring(startOffset, endOffset)` always holds. A token boundary that falls inside a character snaps outward to a whole character in the overlap. No chunk exceeds `size` tokens. Neighbours share `overlap` tokens, except where a single character spans a token boundary.
  4. `ordinal` starts at 0. The chunk ID follows D14.
  5. Metadata is `document_id`, `chunk_index`, `char_start`, `char_end` and the document's `tenant_id`, `sensitivity_label` and `allowed_roles`. `connector_id` is not copied onto chunks.
  6. Per-chunk strong scan (RAG-06). Boundary span of the last `overlap` tokens of chunk N plus the first `overlap` tokens of chunk N+1 (RAG-10), where a match flags both. Weak-phrase density above 5% (RAG-11). A flagged chunk goes to `quarantined` with its rule IDs (RAG-13).
  7. Logs show only the document ID, ordinal, rule ID and count.

### embedding
- **Interface** (spec 03): `ChunkEmbedder.embed(List<Chunk>) → List<EmbeddedChunk>`, `EmbeddedChunk(Chunk chunk, float[] vector)`.
- **`EmbeddingService`**:
  - Splits the input in order into batches of ≤ `maxInputs` chunks and ≤ `maxTokens` estimated tokens. A single chunk always fits, since 512 is far below the limit.
  - Calls the `EmbeddingModel` bean, which is `VoyageEmbeddingModel` with input type `document`.
  - Checks one 1024-dim vector per input, in order.
  - Retries D18's transient failures. The adapter's exception has to say whether a failure is transient, so `VoyageEmbeddingException` gains `isRetryable()` (status 429, 5xx or a timeout).
  - Backoff uses an injectable sleeper, so tests never really sleep.
  - An empty list makes no call. After the last retry → `VoyageEmbeddingException`, and no partial result is returned.

### vectorstore
- **Interface** (spec 04, updated per D22): `ChunkStore.save(List<EmbeddedChunk>)` and `ChunkStore.deleteByDocument(String documentId)`.
- **`VectorStoreService`**:
  - `save` validates that each chunk's metadata has non-blank `tenant_id`, a valid `sensitivity_label` and a non-empty `allowed_roles`. Any chunk missing one → `MissingMetadataException`, and nothing from that batch is saved.
  - It maps each chunk to a Spring AI `Document(id = chunkId, text, metadata)`. It builds a `PgVectorStore` over the shared `JdbcTemplate` with `PrecomputedEmbeddingModel(vectors by chunk ID)`, table `document_chunks`, 1024 dims, `initializeSchema(false)` and validation off, then calls `add`.
  - `PrecomputedEmbeddingModel` throws `IllegalStateException` if it's asked for a document it wasn't given. It never reaches Voyage.
  - `deleteByDocument` runs `delete from document_chunks where metadata->>'document_id' = ?` (bound parameter).

### ingestion (new package, with CLAUDE.md)
- **`IngestionService.ingest(List<DocumentSource>) → IngestionReport`**:
  - More than `maxBatchSize` sources → `BatchTooLargeException`, before any work and with no audit rows.
  - Otherwise, for each source in order: load → chunk → embed → write. Each outcome is caught per document, so a failure never stops the batch (AC2).
  - The report is `IngestionReport(List<DocumentOutcome>)`, where `DocumentOutcome(documentId, connectorId, decision, reasonCode, storedChunks, quarantinedChunks)`.
- **Decision mapping:**

  | Outcome | Decision | Writes |
  |---|---|---|
  | `SourceRejectedException`, `ExtractionFailedException` | `rejected` | Audit only. Old chunks are kept. |
  | `DocumentQuarantinedException` | `quarantined` | `DocumentWriter.quarantineDocument`: deletes old chunks and replaces the document's quarantine rows with one `document`-scope row. Then the audit row. |
  | `VoyageEmbeddingException` | `failed` (`EMBEDDING_FAILED`) | Audit only. Old chunks are kept. |
  | `MissingMetadataException` | `failed` (`MISSING_ACCESS_METADATA`) | Audit only. Old chunks are kept. |
  | `DataAccessException` while writing | `failed` (`STORE_FAILED`) | The transaction rolls back. Audit row in its own transaction. |
  | Any other unexpected `RuntimeException` | `failed` (`INTERNAL_ERROR`) | Audit only. Old chunks are kept. |
  | Success | `accepted` | `DocumentWriter.replaceDocument`: deletes old chunks, saves the accepted ones, and replaces the quarantine rows with one `chunk`-scope row per quarantined chunk. Then the audit row. |
- **`DocumentWriter`**: a separate bean, so `@Transactional` applies. `replaceDocument(...)` and `quarantineDocument(...)` each run in one transaction (AC6). They use the `JdbcTemplate` that joins the JPA transaction.
- **`IngestionAuditLog.record(...)`** (`Propagation.REQUIRES_NEW`) writes exactly one row per attempt (RAG-05).
- **`QuarantineRecords`** keeps the document's quarantine rows. The connector-relative source path is stored as the pointer.
- **`RetentionPurgeJob`** (`@Scheduled(cron = rag.ingestion.retention.cron)`): deletes audit and quarantine rows whose `created_at` is older than `retention.period`. Scheduling is enabled by a `@Profile("!tools")` config class.
- **Logging:**
  - one line per document: document ID, connector ID, decision, reason code and counts. INFO for accepted, WARN for rejected or quarantined, ERROR for failed;
  - one summary line per batch;
  - never text, metadata values, paths or redacted values (DATA-33).

### Persistence: `V2__create_ingestion_audit_and_quarantine.sql` (+ `db/rollback/V2__…`)
- **`ingestion_audit_records`**:
  - `id uuid PK`;
  - `connector_id text NOT NULL`;
  - `document_id text NOT NULL`;
  - `document_hash text NULL` (null when the file was never read);
  - `decision text NOT NULL CHECK (decision IN ('accepted','rejected','quarantined','failed'))`;
  - `reason_code text NULL`;
  - `scan_results jsonb NOT NULL DEFAULT '{}'`, holding rule IDs with counts, redaction counts by type, and the injection-library version;
  - `stored_chunk_count int NOT NULL DEFAULT 0`, `quarantined_chunk_count int NOT NULL DEFAULT 0`;
  - `created_at`, `updated_at timestamptz NOT NULL DEFAULT now()`.

  Indexes: `idx_ingestion_audit_records_document_id` and `idx_ingestion_audit_records_created_at`.
- **`quarantined_items`**:
  - `id uuid PK`;
  - `document_id text NOT NULL`, `connector_id text NOT NULL`;
  - `source_path text NOT NULL` (relative to the connector root);
  - `document_hash text NOT NULL`;
  - `scope text NOT NULL CHECK (scope IN ('document','chunk'))`;
  - `chunk_index int NULL`, `char_start int NULL`, `char_end int NULL`, with a CHECK that chunk scope has all three and document scope has none;
  - `rule_ids text[] NOT NULL`;
  - `created_at`, `updated_at`.

  Indexes: `idx_quarantined_items_document_id` and `idx_quarantined_items_created_at`.
- **`idx_document_chunks_document_id`** on `document_chunks ((metadata->>'document_id'))`.
- The rollback drops both tables and the index.
- The new tables get the same protection as the primary store (DATA-08): no public grants, and spec 04's grant test is extended to them.

### tools
- **`InspectChunksTool`** (`inspect_chunks`):
  - `--document-id` must match `^[0-9a-f]{64}$`. `--limit` must be 1..500 (default 100). Otherwise → exit 2, `VALIDATION_ERROR`.
  - Runs `select id, content, metadata from document_chunks where metadata->>'document_id' = ? order by (metadata->>'chunk_index')::int limit ?` and a count. Read-only.
- **`RunIngestionTestTool`** (`run_ingestion_test`):
  - `--test-class` must match `^[A-Z][A-Za-z0-9_]*(Test|IT)$`.
  - Reads `target/surefire-reports/TEST-*.<class>.xml` and `target/failsafe-reports/TEST-*.<class>.xml` with a secure XML parser (external entities and DTDs disabled).
  - It never runs Maven itself. The script does that.
- **Scripts:** `scripts/tools/inspect_chunks.sh` uses `run_tool` as the existing ones do. `scripts/tools/run_ingestion_test.sh`:
  1. validates the name with the same regex;
  2. deletes that class's old report files;
  3. runs `./mvnw -q -P integration -Dtest=<C> -Dit.test=<C> -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify`, with Maven's output sent to stderr and its exit code ignored;
  4. calls `run_tool run_ingestion_test --test-class=<C>`.
- **`.claude/tools.json`** gains the two entries (Interfaces). `ToolsJsonTest` is updated to the five tools.

### Build and docs
- **pom:**
  - an `integration` profile that binds failsafe's `integration-test`/`verify` goals. They run only under that profile (`skipITs` true by default);
  - direct dependencies on `pdfbox`, `poi-ooxml`, `jsoup` and `libphonenumber`. Versions come from the BOM where it manages them, otherwise from properties. Each is checked against OSS-01..06 and OSS-16..27.
- **Root `CLAUDE.md`:**
  - Maven commands (`./mvnw verify` runs the unit tests; `./mvnw verify -P integration` runs everything and needs Docker);
  - module map rows for `ingestion` and `screening`;
  - the two new tools;
  - the new `rag.ingestion.*` and `rag.embedding.batch.*` keys;
  - a "No Docker" note: the ITs can't run without Docker. For local experiments a developer could point a throwaway profile at Spring AI's `SimpleVectorStore`. That is not built and not supported for tests.
- **Package `CLAUDE.md`s:**
  - new ones for `ingestion` and `screening`;
  - `documentloader` and `chunking` allow `screening` (and documentloader allows PDFBox, POI and jsoup);
  - `vectorstore` notes that `PrecomputedEmbeddingModel` is a local lookup, not an `EmbeddingModel` call;
  - `tools` notes that `run_ingestion_test` only reads report files, and that the database writes come from the tests' throwaway container, never the app's database.
- **Specs 01–04** are updated to match this design: interfaces, connectors and limits, offsets, the quarantine and audit tables, the decisions above, D22's `search` deferral, and the hidden-text limits. Their Cross-review blocks are left blank for the pairs.

## Interfaces

One repo, so there are no interfaces between repos. The interfaces this ticket defines or changes:

**Java:** the records and interfaces under Components (spec 01–04 updates), plus:
```java
package com.capstone.rag.ingestion;
public interface IngestionService { IngestionReport ingest(List<DocumentSource> sources); }
public record IngestionReport(List<DocumentOutcome> outcomes) {}
public record DocumentOutcome(String documentId, String connectorId, Decision decision, String reasonCode, int storedChunks, int quarantinedChunks) {}
public enum Decision { ACCEPTED, REJECTED, QUARANTINED, FAILED }
```
`documentId` in an outcome is computed even for a rejected source (D13). When the connector is unknown, or the path falls outside its root, it is the SHA-256 of the given connector ID + `\n` + the URI's normalised path, so every audit row has one.

**Reason codes:** `CONNECTOR_NOT_ALLOWED`, `OUTSIDE_CONNECTOR_ROOT`, `FILE_NOT_FOUND`, `FILE_TOO_LARGE`, `CHECKSUM_MISMATCH`, `UNSUPPORTED_TYPE`, `TYPE_MISMATCH`, `EXTRACTION_FAILED`, `EMPTY_TEXT`, `HIDDEN_TEXT`, `INJECTION_IN_METADATA`, `INJECTION_IN_TEXT`, `MISSING_ACCESS_METADATA`, `EMBEDDING_FAILED`, `STORE_FAILED`, `INTERNAL_ERROR`.

**Configuration** (`application.yml` defaults):
```yaml
rag:
  ingestion:
    max-file-size: 25MB
    max-batch-size: 50
    connectors: []          # e.g. - { id: handbook, root: /data/handbook, tenant-id: acme, sensitivity-label: internal, allowed-roles: [employee] }
    retention:
      period: 90d
      cron: "0 30 3 * * *"
  embedding:
    batch: { max-inputs: 128, max-tokens: 100000 }
    retry: { max-attempts: 3, initial-backoff: 1s }
  screening:
    phone-default-region: IN
```

**Chunk row metadata** (`document_chunks.metadata`): `{"document_id": "<64 hex>", "chunk_index": 0, "char_start": 0, "char_end": 2101, "tenant_id": "...", "sensitivity_label": "internal", "allowed_roles": ["..."]}`.

**`.claude/tools.json` additions:**
```json
{ "name": "inspect_chunks",
  "description": "Return the stored chunks of one document, in order, with their text and metadata.",
  "command": "scripts/tools/inspect_chunks.sh",
  "input_schema": { "type": "object",
    "properties": { "documentId": { "type": "string", "pattern": "^[0-9a-f]{64}$" },
                    "limit": { "type": "integer", "minimum": 1, "maximum": 500, "default": 100 } },
    "required": ["documentId"], "additionalProperties": false } },
{ "name": "run_ingestion_test",
  "description": "Run one test class (unit or integration) and return its pass/fail result as JSON.",
  "command": "scripts/tools/run_ingestion_test.sh",
  "input_schema": { "type": "object",
    "properties": { "testClass": { "type": "string", "pattern": "^[A-Z][A-Za-z0-9_]*(Test|IT)$" } },
    "required": ["testClass"], "additionalProperties": false } }
```
Scripts take `--document-id=… --limit=…` and `--test-class=…`.

**Tool output (stdout, one JSON object):**

| Tool | Success | Failure |
|---|---|---|
| inspect_chunks | exit 0: `{"documentId":"…","totalChunks":12,"returned":12,"chunks":[{"id":"…","chunkIndex":0,"charStart":0,"charEnd":2101,"content":"…","metadata":{…}}]}`. Unknown ID → `totalChunks: 0`, `chunks: []` | Bad input → exit 2, `{"error":{"code":"VALIDATION_ERROR","message":"…"}}`. DB down → exit 1, `DATABASE_UNAVAILABLE` |
| run_ingestion_test | exit 0: `{"testClass":"IngestionPipelineIT","status":"PASSED","tests":6,"passed":6,"failed":0,"errors":0,"skipped":0,"durationSeconds":41.2,"failures":[]}` | Failing tests → exit 1, `"status":"FAILED"` with `failures:[{"test":"…","type":"…","message":"<≤500 chars>"}]`. Bad name or no report → exit 2, `VALIDATION_ERROR` or `"status":"NOT_FOUND"` |

## Data flow

1. A caller passes `List<DocumentSource>` to `IngestionService`. The batch size is checked.
2. For each source, `DocumentLoaderService` runs connector → path → size → hash/checksum → type → Tika → hidden text → metadata scan → redaction, and returns a `LoadedDocument`.
3. `ChunkingService` runs the full-text scan, splits with offsets, scans the chunks, boundaries and density, and returns accepted and quarantined chunks.
4. `EmbeddingService` embeds the accepted chunks in batches through `VoyageEmbeddingModel` (`document`).
5. `DocumentWriter`, in one transaction, deletes the document's old chunks, saves the new ones through `PgVectorStore` + `PrecomputedEmbeddingModel`, and replaces the document's quarantine rows.
6. `IngestionAuditLog` writes one audit row in its own transaction.
7. A quarantine or rejection at any step skips the later steps and goes to the matching row of the decision table.
8. **inspect_chunks:** script → app (`tools` profile) → `JdbcTemplate` select → JSON.
9. **run_ingestion_test:** script → Maven (one class, `integration` profile) → report XML → app (`tools` profile) parses it → JSON.
10. **Retention:** the daily job deletes audit and quarantine rows older than 90 days.

## Error handling

- Per-document failures never stop a batch. They're logged with IDs and codes only, audited, and returned in the report. A batch over the limit is refused with `BatchTooLargeException` before any work.
- Typed exceptions carry reason codes and rule IDs, never content:
  - `SourceRejectedException`, `ExtractionFailedException` (documentloader);
  - `DocumentQuarantinedException` (screening);
  - `VoyageEmbeddingException` (embedding, now with `isRetryable()`);
  - `MissingMetadataException` (vectorstore);
  - `BatchTooLargeException` (ingestion).
- Tika, PDFBox and POI exceptions are wrapped as `ExtractionFailedException` without their message, since parser messages can quote content.
- Voyage: transient errors are retried 3 times with backoff and logged at WARN with the attempt number. A final failure → `failed`. No key, body or vector is ever logged.
- Database: a failure inside `DocumentWriter` rolls back the whole replace, so old chunks stay. The audit row is still written in its own transaction. If the audit write itself fails, it is logged at ERROR with the document ID, and the batch continues.
- Config: invalid `rag.ingestion.*` fails startup, naming the property. A connector root that doesn't exist fails startup too.
- Tools: as in TKT-6. Bad input → exit 2 before any external call, and failures → exit 1 with no credentials.
- No HTTP API, so SPRING-05..09 and the error envelope still wait for module 15.

## Testing

Unit tests (`*Test`, plain `./mvnw verify`, no Docker) and integration tests (`*IT`, `./mvnw verify -P integration`, Testcontainers `ankane/pgvector`).

No test calls Voyage: the ITs use `FakeEmbeddingConfig` and the unit tests use `MockRestServiceServer` or a fake. Test data uses obviously fake values (`test-`, `example.com`, invented numbers that pass the checksums). Fixture documents (PDF, DOCX, PPTX, HTML, including hidden-text and corrupt variants) are generated in test code with PDFBox, POI and jsoup. No binary fixtures are committed unless generation is impractical.

- **screening:**
  - `InjectionScannerTest`: each required strong phrase and its variants (case, spacing, HTML entities, zero-width padding) is caught. Weak phrases only count toward density. The library version is reported.
  - `SensitiveDataRedactorTest`: one test per marker type. A Luhn-invalid card, a Verhoeff-invalid Aadhaar and look-alike non-PII stay untouched. Redacted values never appear in the result's counts or `toString`.
  - `HiddenTextDetectorTest`: per format, a clean document passes. Each listed hiding technique is found. Zero-width characters are found in text and in metadata.
- **documentloader** (`DocumentLoaderServiceTest`):
  - text extraction from all four formats (AC1);
  - every reason code (unknown connector, path traversal `../`, a symlink escaping the root, over 25 MB, wrong extension, renamed type, checksum mismatch, corrupt PDF, empty text);
  - hidden text and a metadata injection → quarantined (spec 01 AC5, AC6);
  - an email → `[REDACTED:EMAIL]` (spec 01 AC7);
  - the access tags attached (spec 01 AC4);
  - no exception message contains document text.
- **chunking** (`ChunkingServiceTest`):
  - 1,000 tokens → chunks ≤ 512, neighbours share 50, and `text` equals the substring at the offsets (AC3, spec 02 AC1);
  - non-ASCII and emoji text keep the offset invariant;
  - the access tags reach every chunk (spec 02 AC2);
  - a chunk phrase, a phrase split across a boundary (both flagged) and 6% weak density → quarantined (spec 02 AC3–6);
  - a full-text match throws;
  - changing size/overlap through properties changes the chunks (AC3, via `ApplicationContextRunner`);
  - deterministic chunk IDs.
- **embedding** (`EmbeddingServiceTest`):
  - more chunks than one batch → several calls, all returned in order (AC4, spec 03 AC3, AC4);
  - the token cap splits a batch;
  - the input type is `document`;
  - an empty list makes no call;
  - 429/5xx/timeout are retried then succeed, retries are exhausted → exception, a 400 isn't retried, and the sleeper is faked.

  The existing `ApplicationYmlSecretsTest` and `NoSecretsInRepositoryTest` keep covering "no key in code or config" (AC4).
- **vectorstore:**
  - `VectorStoreServiceIT`: save then read the rows (metadata holds only the allowed keys, spec 04 AC3); a missing `allowed_roles` → rejected with nothing saved (spec 04 AC2); `deleteByDocument` removes all (spec 04 AC5); a role without grants can't read `document_chunks`, `ingestion_audit_records` or `quarantined_items` (spec 04 AC6).
  - `PrecomputedEmbeddingModelTest`: an unknown document → `IllegalStateException`.
- **ingestion:**
  - `IngestionPipelineIT` (end to end, AC5, AC6, AC8):
    - a generated 10-page PDF is ingested; the stored count equals the chunker's accepted count, and `CheckPgvectorTool` reports that `rowCount` for `document_chunks` (AC5);
    - a batch of PDF + corrupt file + DOCX → the corrupt one is `rejected` and audited, and the other two are stored (AC2);
    - the same file ingested twice (changed content) leaves only the new chunks, with no duplicate IDs (AC6);
    - a failure injected after the delete rolls back, so the old chunks remain (AC6 transaction);
    - a re-ingest that is now quarantined removes the old chunks;
    - exactly one audit row per attempt (spec 01 AC8);
    - 51 sources → `BatchTooLargeException` with no rows.
  - `RetentionPurgeJobIT`: rows older than 90 days are deleted and newer ones are kept.
  - `IngestionServiceTest`: the decision-table mapping, using mocks.
- **tools:**
  - `InspectChunksToolIT`: returns a document's chunks in order with text and metadata (AC7); unknown ID → empty; bad ID/limit → exit 2; DB down → exit 1.
  - `RunIngestionTestToolTest`: parses passing, failing and erroring surefire/failsafe XML fixtures into the JSON above (AC7); missing report → `NOT_FOUND`; a bad name → exit 2; an XXE payload in the XML isn't resolved.
  - `ToolsJsonTest` updated to five tools.
- **docs:** `ComponentSpecFormatTest` still passes for the updated specs. `ClaudeMdContentTest` is extended: module map rows for `ingestion` and `screening`, and the `-P integration` command.
- **Build:** `./mvnw verify -P integration` passes (AC8), plain `./mvnw verify` passes without Docker, and `./mvnw spotless:check` passes.

## Out of scope

- REST endpoints and any upload UI (module 15). Authentication and rate limiting.
- `ChunkStore.search`, QueryEmbedding, Retrieval, ContextBuilder, Generation (D22).
- A quarantine review workflow or screen. Releasing quarantined content.
- Deleting chunks when a source document is deleted (the method exists, nothing triggers it).
- Connectors other than local folders (S3, SharePoint, web crawl), and scheduled or automatic ingestion.
- OCR of images in documents (RAG-09 applies only when OCR is available, and it isn't).
- Embedding-similarity injection detection (RAG-12 needs a reference set, and none exists).
- NER-based PII detection (DATA-16 applies only when an NER model is available, and none is).
- PII formats for markets other than the US and India.
- Building a `SimpleVectorStore` fallback (documented only).
- A java-review.md skill (D2).
- Evaluation.
- Filling in the specs' Cross-review blocks.

## Amendments

- 2026-12-22 — Architecture: `screening` also depends on jsoup, PDFBox, POI and JTokkit; `vectorstore` also on `config` (planning)
- 2026-12-22 — Components (ingestion) and Interfaces: an unexpected `RuntimeException` is `failed` with `INTERNAL_ERROR` (planning)
- 2026-12-22 — Components (screening): `[REDACTED:SECRET]` also covers labelled card security codes (planning)
