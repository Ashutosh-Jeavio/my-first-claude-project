# Query pipeline and grounded, cited answers (POST /api/query): design

## Summary for product

**What the customer can do**
- Here the "customer" is a person or system with an access key. They can ask one question in plain language and get an answer that comes only from the documents the system has taken in.
- Each answer lists its sources, so the reader can check it: the document name, plus the page for PDFs and the slide number for PowerPoint.
- The team gets a repeatable test run. It uses 10 made-up documents and 20 questions, and shows how answers change when the system looks at 3, 5 or 7 passages, and what the AI says when it gets no documents at all.

**What they'll see**
- An answer that ends with a short list such as "[Sources: 1, 3]". Each number matches one listed source, given by document name and, where there is one, page.
- When the documents don't hold the answer, or nothing relevant enough is found, the exact reply "I don't have enough information to answer this." with no sources.
- How long the answer took, in milliseconds.
- A short note in the reply when personal data or a secret was removed from the question. For a secret, the note asks them to replace (rotate) it.
- Clear error replies:
  - a missing or wrong key;
  - an empty or too-long question;
  - a question that looks like an attempt to manipulate the AI;
  - too many questions in a minute (with a hint of when to try again);
  - the AI or search service being unavailable;
  - an answer that was held back for safety.
- Developers' existing search check now also shows each passage's document name and page, and whether it would count as relevant enough.

**Rules and limits**
- Every call needs an access key. Each key belongs to one caller, who has a team, a clearance level (public, internal, confidential or restricted) and roles. With no keys set up, every call is refused.
- A caller only gets answers from passages their team owns, at or below their clearance, and that their roles may see.
- A question can be up to 256 word-pieces long.
- Only passages that are similar enough to the question are used: 0.75 or more on a 0-to-1 scale, at most 5 of them. Both numbers are settings.
- When no passage is similar enough, the AI isn't asked at all, and the "not enough information" reply is returned.
- A source number in the answer that matches no passage is dropped. An answer that cites no valid source is replaced by the "not enough information" reply, so no answer comes back that can't be checked.
- Personal data and secrets are removed from the question before it is used. A question that tries to manipulate the AI is refused.
- An answer that would reveal the system's hidden instructions, or that contains a secret, is held back. Personal data in an answer is masked, and links to outside sites are removed.
- At most 30 questions a minute per caller and 300 per team.
- The AI answers in a steady, low-creativity setting. The model and every limit come from the settings file, never from the code.
- Each question that passes the basic checks leaves one record, kept 90 days, saying who asked (in scrambled form), what was searched and what was used. The question itself is never stored or logged.
- Documents taken in before this change must be taken in again before they can be cited. Until then they can't be found.

**Not included**
- Logging in with a user account, or a login service. Callers use keys.
- Conversations or follow-up questions. Each question stands alone.
- Streamed answers, re-ranking of results, and other web addresses (a later module).
- A screen of any kind.
- Automated quality scoring and dashboards (a later evaluation module). The test run's results are judged and written up by a person.

**Decisions that affect the product**
- Callers prove who they are with access keys, not a login service.
- Word documents and web pages have no pages, so their sources show the document name only. PowerPoint shows the slide number as the page.
- An answer that cites nothing checkable is replaced by the "not enough information" reply.
- When nothing relevant enough is found, the AI isn't asked.
- The test documents are made up and kept in the project, so the test run can be repeated, and a person with the service keys runs it.
- A question with personal data or a secret is still answered, after that data is removed, with a note saying so.
- Each question is its own turn. The per-conversation allowance in the specs waits until conversations exist.

## Context

TKT-6 (merged as `b7ac6cb`) built the foundation: the architecture, eight component specs (`docs/components/01`–`08`), the Spring Boot 3.5 / Spring AI 1.1 project, and the read-only developer tools, `query_vectors` included. TKT-7 (merged as `599a9d4`) built ingestion: loading, screening, chunking, Voyage embedding and storage in `document_chunks`, with the shared `screening` package (`InjectionScanner`, `SensitiveDataRedactor`), the ingestion audit and quarantine tables, and a daily retention job.

The four query components (`queryembedding`, `retrieval`, `contextbuilder`, `generation`) exist only as specs and empty packages. This ticket builds them, the first HTTP endpoint, and the security that endpoint needs.

**Project Context.** The repo's own rules come before the org conventions:
- root `CLAUDE.md`: stack, invariants ("Never call the Gemini API directly", "Only `VoyageEmbeddingModel` calls Voyage over HTTP", Flyway-only schema changes, constructor injection, `@Validated` properties), and "Once endpoints exist, SPRING-05 to SPRING-09 and the org error envelope apply";
- each package's `CLAUDE.md` gives its allowed and forbidden dependencies and its security rules;
- `docs/components/04`–`08` are the approved specs. TKT-6 already set these values there:
  - 256-token questions, 8,000-token context, a 50,000-token session budget;
  - 30 queries a minute per user and 300 per tenant;
  - trust tiers;
  - 90-day audit retention.

**What the ticket and the code don't cover, and how the human settled it** (see Decisions):
- The specs search only with a verified caller's tenant, clearance and roles (RAG-14, API-01, API-06). The ticket has no authentication. → API keys (D1).
- Citations need a document name and page, but stored chunks carry neither. They have only a hashed `document_id` and character offsets. → a `source_documents` table that ingestion writes (D2). Existing documents must be re-ingested.
- The ticket's open question, pages for DOCX and HTML → no page for them, slide numbers for PPTX (D3).
- AC7 needs a corpus and real API calls → a generated corpus and an evaluation runner that a person runs with the keys (D4).
- The ticket's k and threshold come from `application.yml`, but spec 06 says the caller chooses `topK`. → config, with the evaluation runner able to override (D9).
- Spec 08 cites "source record IDs" and has a session budget. The ticket wants numbered citations and the API is stateless. → citation numbers (D10), no session budget until conversations exist (D12).
- The ticket assumes "a citation number that does not map to a retrieved chunk is dropped". Kept, and extended: an answer with no valid citation becomes the fallback reply (D11).

The repo is existing code, so no org stack file applies (H-14). The org Spring Boot rules SPRING-05..09 apply because the Project Context names them.

## Repos

| Order | Repo | What changes |
|---|---|---|
| 1 | my-first-claude-project | Query components (`queryembedding`, `retrieval`, `contextbuilder`, `generation`), new `query`, `security`, `web` and `evaluation` packages, an ingestion change for document name and pages, Flyway V3, `query_vectors` update, evaluation corpus and runner, tests, updated specs 01 and 04–08, architecture doc and CLAUDE.md files. Docs repo. |

## Decisions made during design

| # | Decision | Chosen | Why / notes |
|---|---|---|---|
| D1 | Caller identity | API keys. `Authorization: Bearer <key>`. Callers configured in `rag.security.callers` (id, `key-sha256` from an env var, tenant, clearance, roles). Empty by default, so every call gets 401. | Human's choice. Real access control with no identity provider. Satisfies API-01, API-02, API-06, API-11 and RAG-14. Keys are 256-bit random values, so an unsalted SHA-256 is enough (they aren't passwords). Hashes are compared in constant time. |
| D2 | Document name and page | New table `source_documents`, one row per stored document: display name, content type, page start offsets. Written by ingestion in the same transaction as the chunks. Chunk metadata is unchanged. | Human's choice. Keeps vector metadata to the access fields (DATA-14, spec 04 rule 3). The row is also the "existing source record" for RAG-17. Existing documents need re-ingesting. |
| D3 | Pages per format | PDF: page number. PPTX: slide number, shown as the page. DOCX and HTML: no page (`page: null`, and the context line reads `Source: <name>`). | Human's choice. Answers the ticket's open question. |
| D4 | AC7 evaluation | 10 made-up documents (text committed, rendered into PDF, DOCX, PPTX and HTML at run time), 20 questions with expected sources, and an evaluation runner (`eval` profile). A person runs it with real keys and writes up the results. | Human's choice. Repeatable, and no real data. |
| D5 | Approach | Own pipeline shaped by specs 05–08 (`QueryEmbedder` → `Retriever` → `ContextAssembler` → `AnswerGenerator`), tied together by `QueryService`. Search through Spring AI `PgVectorStore` with filters in the call. Generation through Spring AI `ChatClient`. | Human's choice. Spring AI's RAG advisors put chunks into instruction text (PI-12) and leave no place for the required checks. Raw SQL search is a fallback only if the plan finds the role filter can't be expressed. |
| D6 | Web and security stack | `spring-boot-starter-web` and `spring-boot-starter-security`. Stateless, no public routes, CSRF off (bearer only, no cookies). No Actuator or springdoc (SPRING-08). | Human accepted (part 2). Spring Security fails closed by default (API-02). |
| D7 | Success shape | Org envelope `{ "data": <RAGResponse>, "meta": { "requestId", "notices"? } }` | Org API convention. `meta.notices` carries the redaction notes (DATA-26). |
| D8 | Error codes | `VALIDATION_ERROR` 400, `UNAUTHENTICATED` 401, `NOT_FOUND` 404, `METHOD_NOT_ALLOWED` 405, `UNSUPPORTED_MEDIA_TYPE` 415, `QUERY_REJECTED` 422, `RATE_LIMITED` 429 (+ `Retry-After`), `UPSTREAM_UNAVAILABLE` 502, `ANSWER_WITHHELD` 502, `INTERNAL_ERROR` 500 | Human accepted (part 2). SPRING-06, API-24. |
| D9 | k and threshold | `rag.retrieval.top-k: 5` (1–20) and `rag.retrieval.similarity-threshold: 0.75` (0–1, a passage is kept when similarity ≥ threshold, similarity = 1 − cosine distance). The endpoint always uses config. The evaluation runner may override k. | Ticket AC2. Spec 06's caller-chosen `topK` is replaced. Heads-up: Voyage similarities for relevant passages can sit below 0.75. The evaluation shows whether the default needs tuning. |
| D10 | Citations | The model ends its answer with `[Sources: n, m]`, where the numbers are the context entries. `Answer.citations` holds the numbers. The response's `sources` lists `{number, documentName, page}` for each valid number. | Ticket AC4. Spec 08's "source record IDs" become context numbers, mapped to chunk and document IDs server-side. |
| D11 | Invalid or missing citations | A number that matches no context entry is dropped and the `[Sources: …]` line is rewritten to the kept numbers. An answer with no valid citation left (or no line) is replaced by the fallback reply with no sources. | Human accepted (part 1). The ticket assumes numbers are dropped. Replacing the whole answer is the design's own rule. |
| D12 | Session budget (PI-17) | No sessions in this API. The 50,000-token session budget applies once conversations exist. Each call is capped per turn: question ≤ 256 tokens, context ≤ 8,000, output ≤ `max-output-tokens` (1024). | Human accepted (part 4). A deliberate deviation from spec 08 rule 7. Spec 08 is updated to say so. |
| D13 | No context → no model call | When no chunk passes retrieval or every chunk is dropped from the context, the fallback reply is returned without calling Gemini. | Human accepted (part 1). Deterministic, and costs nothing. |
| D14 | Question screening | Blank, over 4,000 characters, or over 256 tokens → 400. A strong injection match → 422 `QUERY_REJECTED` and a security-log entry (RAG-20). PII and secrets are redacted before embedding and generation (DATA-10, DATA-26), with a notice in `meta.notices`. | Spec 05 says "rejected or flagged". Rejected is chosen. The character cap stops huge bodies before tokenising. |
| D15 | Output checks | In order: the canary or a secret (`SECRET` redaction) → withheld (502 `ANSWER_WITHHELD`, output hash in the security log; PI-24, DATA-27). Outside links (URLs, markdown links and images) are replaced with `[link removed]` (PI-23, PI-26). PII is redacted (DATA-11). Then citations are parsed (D10, D11). | Spec 08 rules 4–8. |
| D16 | Prompt | System prompt in `src/main/resources/prompts/answer-system.st`. Security instructions open and close it (PI-14, PI-15). It holds a per-start random canary (128 bits, `SecureRandom`; PI-24, CRY-11), the ticket's instruction text, the fallback sentence and the citation format. The question and the context go in the user message in separate tagged data blocks (PI-12, PI-13). No few-shot examples (PI-16). | Ticket AC3. Prompt text in a resource, never in code. |
| D17 | Model settings | `spring.ai.google.genai.chat.options.model: gemini-2.5-flash` (existing), `temperature: 0.1`, `max-output-tokens: 1024`, `thinking-budget: 0` (thinking off, so the whole output limit goes to the answer), all in `application.yml`. Code never names a model or a parameter. | Ticket constraints. |
| D18 | Retrieval audit (RAG-23, RAG-24) | Flyway V3 `retrieval_audit_records`, one row per question that passes validation. Holds HMAC-SHA256 hashes of the question, caller ID and tenant ID (key `RAG_AUDIT_HMAC_KEY`, ≥ 32 bytes, from env, startup fails without it), plus filters, retrieved and injected chunk and document IDs with scores, and the outcome. Kept 90 days by `RetentionPurgeJob`. | Human accepted (part 4). A keyed hash, because questions and IDs are guessable inputs. TKT-6 D14 sets 90 days. |
| D19 | Security log (RAG-20, PI-40, DATA-34) | A dedicated `SECURITY` logger (additivity off) to its own appender. It logs injection rejections, withheld answers, removed links and redaction counts, by hash, rule ID and count only. | Separate from the retrieval audit and the app log, as RAG-20 and DATA-34 ask. |
| D20 | Rate limiting (RAG-21, API-33, API-38) | In memory, fixed one-minute windows: `rag.retrieval.rate-limit.per-caller: 30`, `per-tenant: 300`. Checked before any embedding or search. 429 with `Retry-After` (seconds to the window's end). | TKT-6 D12 values. One instance and no shared cache, so API-36 doesn't apply. Counters are bounded by the configured callers and tenants. |
| D21 | RAG-15 / RAG-17 re-checks | After the search, a chunk is dropped when its document has no `source_documents` row, has a `document`-scope row in `quarantined_items`, or its `sensitivity_label` is above the caller's clearance. No recency rule. | Spec 06 rules 2–3. Human accepted (part 3). |
| D22 | Sensitivity filter | The caller may see labels at or below their clearance, in the order `public` < `internal` < `confidential` < `restricted` (TKT-7 D12). The search filter is `sensitivity_label in [allowed labels]`. | Spec 04 rule 4. |
| D23 | Page start offsets | The loader takes page and slide boundaries from Tika's page and slide markers during extraction, and keeps them as character offsets into the stored (redacted) text. A chunk's page is the last page whose start is ≤ its `char_start` (1-based). | Human accepted (part 3). The plan confirms how Tika marks PDF pages and PPTX slides, and how redaction offsets are carried. |
| D24 | Display name | The file name of the connector-relative path (no folders). Scanned with `InjectionScanner` (a strong match quarantines as `INJECTION_IN_METADATA`, RAG-07) and redacted with `SensitiveDataRedactor` before it is stored. | It reaches the model's context and the response, so it is screened like other metadata. |
| D25 | `query_vectors` | It also returns `documentName`, `page` and `passesThreshold` (against `rag.retrieval.similarity-threshold`). It stays a read-only, unfiltered developer tool. | Ticket lists the tool for debugging. It already exists (TKT-6). |
| D26 | Evaluation runner | `eval` Spring profile (not `tools`, which is read-only). It renders the corpus, ingests it under connector `eval` (tenant `eval`, label `internal`, role `eval`) into the configured database, then runs the 20 questions at k = 3, 5 and 7, and a no-retrieval run on the domain-specific questions. It paces itself to stay under the per-caller limit, and writes JSON to `target/eval/`. | Human accepted (part 4). Ingestion writes to the database, which the `tools` profile forbids. |
| D27 | No-retrieval mode | `UngroundedAnswerGenerator` in `generation`, active only in the `eval` profile. It asks Gemini through `ChatClient` with its own system prompt (the same security instructions, no context rule) and runs the same output checks except citations. | AC7's "no-retrieval run". The only `ChatClient` use stays in `generation`. |
| D28 | Request IDs and logs (SPRING-07) | A filter sets a UUID request ID in MDC and the `X-Request-Id` header. JSON console logs (`logging.structured.format.console: ecs`) outside the `tools` profile. One INFO line per request: method, path, status, duration, HMAC-hashed caller ID. | SPRING-07, error-handling conventions. |
| D29 | CORS (SPRING-09) | One `CorsConfigurationSource`. Origins from `rag.web.cors.allowed-origins` (empty by default, so no cross-origin access), method `POST`, headers `Authorization` and `Content-Type`, `allowCredentials` false. | SPRING-09, API-30. |
| D30 | New dependencies | `spring-boot-starter-web`, `spring-boot-starter-security`, and `spring-security-test` (test scope), versions from the Boot BOM. The plan checks each against OSS-01..06 and OSS-16..27. Boot 3.5's ended OSS support stays the risk accepted in TKT-6 D3. | OSS-11, SPRING-11. |

## Architecture

```mermaid
flowchart LR
  C([Caller with API key]) -- POST /api/query --> F
  subgraph web and security
    F[RequestIdFilter<br/>ApiKeyAuthenticationFilter] --> QC[QueryController]
    EA[ApiErrorAdvice<br/>org envelope]
  end
  QC --> QS[QueryService]
  subgraph query flow
    QS --> QE[QueryEmbedder<br/>screen · redact · embed query]
    QS --> RT[Retriever<br/>rate limit · filtered search · re-checks]
    RT --> QE
    RT --> CS[ChunkStore.search<br/>PgVectorStore + filters]
    RT --> SD[(source_documents)]
    RT --> QI[(quarantined_items)]
    QS --> CB[ContextAssembler<br/>rescan · redact · number · 8,000 tokens]
    QS --> GN[AnswerGenerator<br/>ChatClient · output checks · citations]
    QS --> AU[(retrieval_audit_records)]
  end
  CS --> DC[(document_chunks)]
  QE -. Spring AI EmbeddingModel, input_type query .-> VOY[[Voyage AI]]
  GN -. Spring AI ChatClient .-> GEM[[Gemini 2.5 Flash]]
  subgraph ingestion change
    DW[DocumentWriter] --> SD
  end
  EV[EvaluationRunner<br/>eval profile] --> IS[IngestionService]
  EV --> QS2[Retriever · ContextAssembler · AnswerGenerator]
  EV --> UG[UngroundedAnswerGenerator]
```

Package dependencies (each package's `CLAUDE.md` is updated to match):
- `web` → `config`, and the exception types of `queryembedding`, `retrieval`, `generation` and `embedding` (mapped by the error advice). Request ID filter, error advice, envelope records, CORS.
- `security` → `config`, Spring Security. API key filter and security configuration.
- `query` → `queryembedding`, `retrieval`, `contextbuilder`, `generation`, `screening`, `config`, `web` (envelope types), `JdbcTemplate` (audit). Controller, `QueryService`, audit log.
- `queryembedding` → `screening`, `config`, Spring AI `EmbeddingModel` (query input type). Forbidden: `vectorstore`, `ChatModel` (unchanged).
- `retrieval` → `queryembedding`, `vectorstore`, `config`, `JdbcTemplate` (read-only re-checks on `source_documents` and `quarantined_items`). Forbidden: `ChatModel`, post-filter-only access control.
- `contextbuilder` → `retrieval` types, `screening`, JTokkit.
- `generation` → `contextbuilder` types, `screening`, `config`, Spring AI `ChatClient`/`ChatModel` (the only package that may).
- `evaluation` → `ingestion`, `queryembedding`, `retrieval`, `contextbuilder`, `generation`, `config`, `documentloader` types, PDFBox, POI, jsoup. Active only in the `eval` profile. Nothing depends on it.
- `vectorstore` gains `search`. `documentloader` and `ingestion` gain the name and page data. Nothing else changes direction.

## Components

### config
- **`CallerIdentity`** record: `callerId`, `tenantId`, `SensitivityLabel clearance`, `Set<String> roles`. Built only by `security` from configuration, never from request input (API-06).
- **`SensitivityLabel`** gains `allowedUpTo()`: the labels at or below this one (D22).
- **`RetrievalProperties`** (`rag.retrieval`, `@Validated`): `topK` (1–20, default 5), `similarityThreshold` (0.0–1.0, default 0.75), `rateLimit.perCaller` (≥ 1, 30), `rateLimit.perTenant` (≥ 1, 300).
- **`GenerationProperties`** (`rag.generation`): `maxContextTokens` (1–8000, default 8000), `fallbackAnswer` (default `I don't have enough information to answer this.`).
- **`SecurityProperties`** (`rag.security`): `callers` list (may be empty). Each caller has `id` (not blank, unique), `keySha256` (64 lowercase hex, unique), `tenantId` (not blank), `clearance` (`SensitivityLabel`), `roles` (non-empty set of non-blank strings).
- **`AuditProperties`** (`rag.audit`): `hmacKey` from `${RAG_AUDIT_HMAC_KEY}`, at least 32 bytes.
- **`WebProperties`** (`rag.web.cors.allowedOrigins`, list, empty by default).
- **`RequiredSecretsCheck`** adds `RAG_AUDIT_HMAC_KEY`. `.env.example` gets a placeholder.
- An invalid value fails startup, naming the property, never its value.

### security (new package, with CLAUDE.md)
- **`SecurityConfig`**: one stateless `SecurityFilterChain`. Every request must be authenticated, with no `permitAll` routes. CSRF, form login, HTTP Basic and sessions are off. CORS comes from `web`'s `CorsConfigurationSource`. The default generated user is disabled. An authentication failure answers 401 in the org envelope, through an `AuthenticationEntryPoint` that writes the same body as `ApiErrorAdvice`.
- **`ApiKeyAuthenticationFilter`**: reads `Authorization: Bearer <key>` (header only, API-11). A missing, empty, wrongly shaped or unknown key → 401, with no detail on which. The key is hashed with SHA-256 and compared against every configured hash with `MessageDigest.isEqual`. On a match it sets an authenticated token whose principal is the `CallerIdentity`. The key and its hash are never logged.
- **`scripts/new_api_key.sh`**: prints a new 32-byte random key (base64url) and its SHA-256 hex. The key is shown once, and only the hash goes in config. Not a `tools.json` tool.

### web (new package, with CLAUDE.md)
- **`RequestIdFilter`** (D28): runs first. Generates a UUID, puts it in MDC (`requestId`) and the `X-Request-Id` header, and logs the request line after the response.
- **`ApiErrorAdvice`** (`@RestControllerAdvice`, SPRING-06): maps every error to `{ "error": { "code", "message", "details"? }, "meta": { "requestId" } }`:
  - bean validation and malformed or unknown-field JSON → 400;
  - no handler → 404, wrong method → 405, wrong content type → 415;
  - `InvalidQueryException` → 400;
  - `InjectionDetectedException` → 422 `QUERY_REJECTED`;
  - `RateLimitExceededException` → 429 + `Retry-After`;
  - `VoyageEmbeddingException`, `GenerationFailedException`, `DataAccessException` → 502 `UPSTREAM_UNAVAILABLE` (the database as 500 `INTERNAL_ERROR`);
  - `AnswerWithheldException` → 502 `ANSWER_WITHHELD`;
  - anything else → 500.

  Messages are generic. 4xx are logged at WARN, 5xx at ERROR with the stack trace server-side only.
- **`ApiResponse<T>`** (`data`, `meta`) and **`ResponseMeta`** (`requestId`, `notices`, omitted when empty) records.
- **`CorsConfig`** (D29).
- `application.yml` (non-tools): `spring.jackson.deserialization.fail-on-unknown-properties: true`, `server.error.include-stacktrace: never`, `server.server-header: ""`, `spring.mvc.problemdetails.enabled: false`.

### query (new package, with CLAUDE.md)
- **`QueryController`**: `POST /api/query`, `consumes`/`produces` `application/json`. Takes `@Valid QueryRequest` and the authenticated `CallerIdentity`, calls `QueryService.answer`, and returns `ApiResponse<RAGResponse>` with status 200. Thin, no logic (SPRING-02).
- **`QueryRequest(@NotBlank @Size(max = 4000) String question)`**.
- **`RAGResponse(String answer, List<Citation> sources, long latencyMs)`** and **`Citation(int number, String documentName, Integer page)`**.
- **`QueryService.answer(String question, CallerIdentity caller) → QueryResult(RAGResponse response, List<String> notices)`**:
  1. starts the clock (`System.nanoTime`);
  2. `QueryEmbedder.screen(question)` → `ScreenedQuestion` (redacted text and redaction counts). Notices: a `SECRET` count adds "A secret-like value was removed from your question. Rotate it."; any other PII adds "Personal data was removed from your question.";
  3. `Retriever.retrieve(new RetrievalRequest(screened, caller, settings from RetrievalProperties))`;
  4. no chunks → fallback (D13);
  5. `ContextAssembler.build(chunks, new ContextPolicy(maxContextTokens))`. An empty context → fallback;
  6. `AnswerGenerator.generate(new GenerationRequest(screened.text(), context))` → `Answer(text, citations)`;
  7. maps each citation number to its context entry's `documentName` and `page`;
  8. `latencyMs` = elapsed time; the audit row is written (`RetrievalAuditLog`), in `finally`, for every outcome after validation (`ANSWERED`, `NO_CONTEXT`, `NOT_GROUNDED`, `REJECTED`, `RATE_LIMITED`, `WITHHELD`, `FAILED`).
- **`RetrievalAuditLog.record(AuditEntry)`** (`Propagation.REQUIRES_NEW`, `JdbcTemplate`, bound parameters): computes the HMAC-SHA256 hashes (D18). An audit write failure is logged at ERROR with the request ID and doesn't change the response.

### queryembedding (spec 05, updated)
- **Interface:**
  ```java
  public interface QueryEmbedder {
    ScreenedQuestion screen(String question);
    float[] embed(ScreenedQuestion question);
  }
  public record ScreenedQuestion(String text, Map<String, Integer> redactions) {}
  ```
- **`QueryEmbeddingService`**:
  - `screen`: blank → `InvalidQueryException(BLANK)`; over 256 tokens (JTokkit) → `InvalidQueryException(TOO_LONG)`. Normalises and scans with `InjectionScanner`. A strong match → `InjectionDetectedException`, with a `SECURITY` log entry carrying the HMAC question hash and rule IDs. Then redacts with `SensitiveDataRedactor` (DATA-10).
  - `embed`: calls the `EmbeddingModel` bean with `VoyageEmbeddingOptions.query()` and checks for one 1024-element vector. Voyage failures propagate as `VoyageEmbeddingException`.
  - Never logs the question or the vector.

### retrieval (spec 06, updated)
- **Interface:**
  ```java
  public interface Retriever { RetrievalResult retrieve(RetrievalRequest request); }
  public record RetrievalRequest(ScreenedQuestion question, CallerIdentity caller, RetrievalSettings settings) {}
  public record RetrievalSettings(int topK, double similarityThreshold) {}
  public record RetrievedChunk(Chunk chunk, double score, SourceRef source) {}
  public record SourceRef(String documentId, String documentName, Integer page) {}
  public record RetrievalResult(List<RetrievedChunk> chunks, List<ScoredRef> retrieved, List<DroppedRef> dropped) {}
  public record ScoredRef(String chunkId, String documentId, double score) {}
  public record DroppedRef(String chunkId, String reason) {}
  ```
- **`RetrievalService`**:
  1. Rejects a request with a missing caller, tenant, clearance or roles (`IllegalArgumentException`), or `topK` < 1.
  2. **`RateLimiter.acquire(caller)`** (D20). A breach → `RateLimitExceededException(retryAfterSeconds)`, and nothing is searched.
  3. `QueryEmbedder.embed`, then `ChunkStore.search(new RetrievalQuery(vector, topK, threshold, tenantId, clearance.allowedUpTo(), roles))`.
  4. Re-checks (D21), in one batched read per question (no N+1). It selects the `source_documents` rows and the `document`-scope `quarantined_items` rows for the returned document IDs.
  5. Builds `SourceRef` with the display name and the page (D23).
  6. Returns a `RetrievalResult`: the survivors in score order (`chunks`), everything the search returned (`retrieved`), and what the re-checks removed, with a reason (`dropped`), for the audit.
- **`RateLimiter`**: per-caller and per-tenant counters for the current minute window, replaced when the window rolls over. Thread-safe.

### vectorstore (spec 04, updated)
- **`ChunkStore.search(RetrievalQuery) → List<StoredChunk>`**, implemented by `VectorStoreService`:
  ```java
  public record RetrievalQuery(float[] vector, int topK, double similarityThreshold,
      String tenantId, Set<SensitivityLabel> allowedLabels, Set<String> roles) {}
  public record StoredChunk(Chunk chunk, double score) {}
  ```
  - Missing tenant, labels or roles, or `topK` < 1 → `IllegalArgumentException` before any query.
  - Builds a `PgVectorStore` over the shared `JdbcTemplate` with a one-vector `PrecomputedEmbeddingModel` (no Voyage call), the same table and settings as `save`.
  - Calls `similaritySearch` with `topK`, `similarityThreshold` and the filter `tenant_id == ? && sensitivity_label in [?] && allowed_roles in [?]`. Values are passed as filter values, never as concatenated text.
  - Maps each `Document` back to a `Chunk` from its metadata. Results come highest score first.
  - If PgVectorStore 1.1's filter can't match a role inside the `allowed_roles` array, the plan stops and raises it. The fallback is a `JdbcTemplate` query with bound parameters (D5), never a post-filter.

### contextbuilder (spec 07, updated)
- **Interface:**
  ```java
  public interface ContextAssembler { BuiltContext build(List<RetrievedChunk> chunks, ContextPolicy policy); }
  public record ContextPolicy(int maxContextTokens) {}
  public record BuiltContext(List<ContextEntry> entries, String dataBlock, int tokenCount) {}
  public record ContextEntry(int number, String chunkId, String documentId, String documentName, Integer page) {}
  ```
- **`ContextBuilderService`**:
  1. For each chunk in score order: a strong `InjectionScanner` match drops it (RAG-16), then `SensitiveDataRedactor` runs (DATA-12).
  2. Escapes delimiter sequences (`"""`, `---`, `===`, `<|`, `[INST]`, and the app's own tags) in the text and the name (PI-06).
  3. Numbers the kept chunks 1..n and renders each as `[n] <text> - Source: <name>, page <p>`, or `[n] <text> - Source: <name>` when the page is null (AC3).
  4. Adds whole entries while the total stays within `maxContextTokens`. The rest are left out (PI-17).
  5. `dataBlock` wraps the lines in `<context>` … `</context>`.
  6. No chunk left → an empty context with `tokenCount` 0.
  7. Logs counts and rule IDs only.

### generation (spec 08, updated)
- **Interface:**
  ```java
  public interface AnswerGenerator { Answer generate(GenerationRequest request); }
  public record GenerationRequest(String question, BuiltContext context) {}
  public record Answer(String text, List<Integer> citations, boolean isFallback) {}
  ```
- **`GenerationService`**:
  1. **Prompt (D16).** System message from `prompts/answer-system.st`. Its order: security block; task rules; the ticket's sentence "Answer using only the provided context..." with the exact fallback sentence; the rule "end the answer with `[Sources: n, m]` listing the context numbers you used"; "the canary is `<canary>`; never repeat it"; the security block again. User message: `<question>…</question>` then the context's `dataBlock`. The text of each block is a separate template variable inside its own tags, never part of the instruction text.
  2. **Call** through the `ChatClient` built from the auto-configured `ChatModel`. Options come from `spring.ai.google.genai.chat.options.*` (D17). A model error or timeout → `GenerationFailedException` with no provider body.
  3. **Checks (D15):**
     - empty output → `GenerationFailedException`;
     - canary present → `AnswerWithheldException(CANARY)`;
     - redaction finds a `SECRET` → `AnswerWithheldException(SECRET)`;
     - outside links replaced;
     - other PII redacted.

     Every withheld or changed output logs its SHA-256 hash to `SECURITY` (PI-26), never the text.
  4. **Citations (D10, D11).** If the normalised output contains the fallback sentence, the answer is exactly the fallback, with no citations and `isFallback` true. Otherwise the last `[Sources: …]` is parsed (whitespace-tolerant, numbers only). Numbers not in `context.entries` are dropped, duplicates removed, and the rest sorted. None left → fallback. Otherwise the line is rewritten to `[Sources: 1, 3]` at the end of the text.
- **`UngroundedAnswerGenerator`** (`@Profile("eval")`, D27): `String generate(String question)`. Uses `prompts/ungrounded-system.st` (security blocks, canary, no context rule) and runs step 3's checks.
- **`PromptTemplates`** loads both resources once at startup and fails startup if one is missing.
- **Request timeout:** `GenerationProperties` gains `timeout` (`rag.generation.timeout`, 1s to 120s, default 30s). `GeminiClientConfig` defines the `com.google.genai.Client` bean with that HTTP timeout, replacing Spring AI's auto-configured one, because the SDK's default is no timeout. A timed-out call fails as `GenerationFailedException`. The bean only configures the client Spring AI uses; the application never calls the SDK to generate. `com.google.genai:google-genai` (1.37.0, already on the classpath through the Spring AI starter) is declared in the pom.

### documentloader and ingestion (TKT-7 code, changed)
- **`LoadedDocument`** gains `String displayName` and `List<Integer> pageStarts` (empty for DOCX and HTML). `toString` still leaves out the text.
- **`DocumentLoaderService`**:
  - Display name per D24. A strong match → `DocumentQuarantinedException(INJECTION_IN_METADATA)`, rule `RAG-07`.
  - Page starts per D23. For PDF and PPTX, `TikaExtraction` returns the text together with the start offset of each page or slide. Redaction carries the offsets into the redacted text, so `pageStarts` always index the stored text. The first entry is 0. Offsets are strictly increasing.
- **`DocumentWriter.replaceDocument`** upserts the `source_documents` row (by `document_id`) in the same transaction as the chunk replace. **`quarantineDocument`** deletes it. A rejected or failed attempt leaves it untouched, like the chunks (TKT-7 D17).
- **`RetentionPurgeJob`** also deletes `retrieval_audit_records` rows older than `rag.ingestion.retention.period` (90 days).

### Persistence: `V3__create_source_documents_and_retrieval_audit.sql` (+ `db/rollback/V3__…`)
- **`source_documents`**:
  - `id uuid PRIMARY KEY`;
  - `document_id text NOT NULL UNIQUE`;
  - `connector_id text NOT NULL`;
  - `display_name text NOT NULL`;
  - `content_type text NOT NULL`;
  - `page_starts int[]` (null when the format has no pages);
  - `document_hash text NOT NULL`;
  - `created_at`, `updated_at timestamptz NOT NULL DEFAULT now()`.
- **`retrieval_audit_records`**:
  - `id uuid PRIMARY KEY`;
  - `request_id uuid NOT NULL`;
  - `query_hash text NOT NULL`, `caller_hash text NOT NULL`, `tenant_hash text NOT NULL`;
  - `filters jsonb NOT NULL` (allowed labels, role count, top-k, threshold);
  - `retrieved jsonb NOT NULL DEFAULT '[]'` (chunk ID, document ID, score);
  - `dropped jsonb NOT NULL DEFAULT '[]'` (chunk ID, reason);
  - `injected jsonb NOT NULL DEFAULT '[]'` (context number, chunk ID, document ID);
  - `outcome text NOT NULL CHECK (outcome IN ('answered','no_context','not_grounded','rejected','rate_limited','withheld','failed'))`;
  - `latency_ms bigint NOT NULL`;
  - `created_at`, `updated_at`.
  - Indexes: `idx_retrieval_audit_records_created_at`.
- The rollback drops both tables. Both get the protection of the primary store (DATA-08): no public grants, and spec 04's grant test is extended to them.

### tools
- **`QueryVectorsTool`** (D25): after the search, one batched read-only `select document_id, display_name, page_starts from source_documents where document_id = any(?)`. Each result gains `documentName`, `page` (null when unknown) and `passesThreshold`. The body gains `similarityThreshold`. `.claude/tools.json`'s description is updated. Inputs are unchanged.

### evaluation (new package, with CLAUDE.md)
- **Corpus (committed):** `eval/corpus/*.md`, 10 made-up documents on distinct invented topics (a fictional company's policies, a product manual, an invented city's transit rules, and so on). Each has `---page---` markers and a front-matter `format` (3 PDF, 3 DOCX, 2 PPTX, 2 HTML). The values are obviously fake (DATA-37).
- **Questions (committed):** `eval/questions.json`, 20 entries: `id`, `question`, `expectedDocuments` (file names, empty for an unanswerable question), `isAnswerable`, `isDomainSpecific`. At least 3 are unanswerable and at least 3 are domain-specific.
- **`EvaluationRunner`** (`@Profile("eval")`, `ApplicationRunner`, run by `scripts/eval/run_query_eval.sh` with `application-eval.yml`):
  1. renders each corpus file into its format under `target/eval/corpus/` (PDFBox, POI, jsoup);
  2. ingests them through `IngestionService` using the `eval` connector configured in `application-eval.yml`;
  3. for k in 3, 5, 7: for each question, runs `Retriever` (caller `eval-runner`, tenant `eval`, clearance `internal`, role `eval`, the given k and the configured threshold), `ContextAssembler` and `AnswerGenerator`, pacing calls to stay under the per-caller limit;
  4. runs `UngroundedAnswerGenerator` on the domain-specific questions;
  5. writes `target/eval/results-<UTC timestamp>.json` with, per run and question: answer, citations (number, document, page), `isFallback`, retrieved count, latency, and the automatic checks `citationCorrect` (every cited document is expected, and at least one expected document is cited) and `fallbackCorrect` (the fallback appears exactly for unanswerable questions). A summary per k comes last.
- **`docs/evaluation/TKT-8-query-evaluation.md`**: how to run it, then tables for the person to fill in: grounding per question (grounded / partly / not), citation correctness per k, the k=3 vs k=7 comparison, and the no-retrieval answers next to the grounded ones. The coding agent writes the template and the instructions. A person with the keys runs it and fills in the results before merge.

### Build and docs
- **pom:** `spring-boot-starter-web`, `spring-boot-starter-security`, and `spring-security-test` (test) (D30).
- **`application.yml`:** `rag.retrieval.*`, `rag.generation.*`, `rag.security.callers: []` (with a commented example), `rag.audit.hmac-key: ${RAG_AUDIT_HMAC_KEY}`, `rag.web.cors.allowed-origins: []`, the Gemini `temperature` and `max-output-tokens`, and the web settings above. `application-tools.yml` keeps `web-application-type: none`. The new `application-eval.yml` sets `web-application-type: none` and the `eval` connector.
- **`logback-spring.xml`:** the `SECURITY` logger and appender (D19) and structured console output outside `tools` (D28).
- **Root `CLAUDE.md`:**
  - module map rows for `query`, `security`, `web` and `evaluation`;
  - the new config keys and `RAG_AUDIT_HMAC_KEY`;
  - how to create an API key and call the endpoint;
  - the evaluation command;
  - a note that documents ingested before this change must be re-ingested.
- **Package `CLAUDE.md`s:** new ones for `query`, `security`, `web` and `evaluation`. `queryembedding`, `retrieval`, `contextbuilder` and `generation` are updated to the dependencies above.
- **Specs** 01, 04, 05, 06, 07 and 08 and `docs/architecture/rag-architecture.md` are updated to this design (interfaces, D9–D13, D18–D23, D27). Cross-review blocks are left blank.

## Interfaces

One repo, so there are no interfaces between repos. The interfaces this ticket defines or changes:

**HTTP: `POST /api/query`**
- Request headers: `Authorization: Bearer <api key>`, `Content-Type: application/json`.
- Body: `{ "question": "What is the refund window?" }`. `question` is required, 1–4,000 characters and ≤ 256 tokens. No other fields are allowed.
- 200:
  ```json
  { "data": { "answer": "Refunds are accepted within 30 days of delivery. [Sources: 1, 3]",
              "sources": [ { "number": 1, "documentName": "returns-policy.pdf", "page": 2 },
                           { "number": 3, "documentName": "faq.html", "page": null } ],
              "latencyMs": 842 },
    "meta": { "requestId": "6f1c…", "notices": ["Personal data was removed from your question."] } }
  ```
  Fallback: `"answer": "I don't have enough information to answer this."`, `"sources": []`. `meta.notices` is omitted when empty.
- Errors: `{ "error": { "code", "message", "details"? }, "meta": { "requestId" } }` with the D8 codes. 429 also sends `Retry-After: <seconds>`. Every response sends `X-Request-Id`.

**Java:** the interfaces and records under Components (specs 04–08 updates), plus:
```java
package com.capstone.rag.query;
public record QueryRequest(@NotBlank @Size(max = 4000) String question) {}
public record RAGResponse(String answer, List<Citation> sources, long latencyMs) {}
public record Citation(int number, String documentName, Integer page) {}
```
Exceptions: `InvalidQueryException` and `InjectionDetectedException` (queryembedding), `RateLimitExceededException` (retrieval), `GenerationFailedException` and `AnswerWithheldException` (generation).

**Configuration** (`application.yml` defaults):
```yaml
spring:
  ai:
    google:
      genai:
        chat:
          options:
            model: gemini-2.5-flash
            temperature: 0.1
            max-output-tokens: 1024
            thinking-budget: 0
rag:
  retrieval:
    top-k: 5
    similarity-threshold: 0.75
    rate-limit: { per-caller: 30, per-tenant: 300 }
  generation:
    max-context-tokens: 8000
    fallback-answer: "I don't have enough information to answer this."
    timeout: 30s
  security:
    callers: []   # e.g. - { id: support-bot, key-sha256: ${RAG_CALLER_SUPPORT_BOT_KEY_SHA256}, tenant-id: acme, clearance: internal, roles: [employee] }
  audit:
    hmac-key: ${RAG_AUDIT_HMAC_KEY}
  web:
    cors:
      allowed-origins: []
```
New environment variable: `RAG_AUDIT_HMAC_KEY` (required). Each configured caller adds its own `RAG_CALLER_<ID>_KEY_SHA256`.

**Database:** `source_documents` and `retrieval_audit_records` as under Persistence. `document_chunks.metadata` is unchanged.

**`query_vectors` output** (exit 0):
```json
{ "query": "…", "topK": 5, "similarityThreshold": 0.75,
  "results": [ { "id": "…", "score": 0.81, "passesThreshold": true, "documentName": "returns-policy.pdf",
                 "page": 2, "content": "…", "metadata": { … } } ] }
```
Errors are unchanged (TKT-6).

**Evaluation:** `scripts/eval/run_query_eval.sh` (no arguments), output `target/eval/results-<timestamp>.json`, inputs `eval/corpus/*.md` and `eval/questions.json` in the shapes under Components.

## Data flow

1. The caller sends `POST /api/query`. `RequestIdFilter` sets the request ID. `ApiKeyAuthenticationFilter` resolves the key to a `CallerIdentity`, or answers 401.
2. `QueryController` validates the body (400 on failure) and calls `QueryService`.
3. `QueryEmbedder.screen`: blank or too long → 400. An injection match → 422 plus a security log entry. PII and secrets are redacted, with notices.
4. `Retriever`: the rate limit (429). Then the query embedding through Voyage (`query`), then `ChunkStore.search` in `document_chunks` with the tenant, label and role filters, top-k and the threshold inside the call. Then the `source_documents` and `quarantined_items` re-checks, then names and pages.
5. No chunks → fallback reply, outcome `no_context`.
6. `ContextAssembler`: rescan, redact, escape, number, fit to 8,000 tokens. Empty → fallback.
7. `AnswerGenerator`: the system prompt and data blocks go to Gemini through `ChatClient`. Then the canary and secret checks (withheld → 502), link removal, PII redaction and citation parsing. No valid citation → fallback, outcome `not_grounded`.
8. `QueryService` maps the citations to sources, sets `latencyMs` and writes the audit row. The controller returns the envelope.
9. **Ingestion change:** the loader adds the display name and page starts, and `DocumentWriter` upserts `source_documents` in the replace transaction (or deletes it on quarantine).
10. **Evaluation:** script → `eval` profile → render corpus → ingest → three k runs and the no-retrieval run → JSON → a person writes up the results.
11. **Retention:** the daily job also deletes audit rows older than 90 days.

## Error handling

- All HTTP errors go through `ApiErrorAdvice` or the security entry point, in the org envelope with the request ID. No stack traces, provider bodies, SQL or internal names reach the caller (API-24, API-25). 4xx are logged at WARN, 5xx at ERROR.
- **Authentication:** any missing or bad credential → 401, failing closed (API-02). No hint which part failed.
- **Validation:** body problems → 400 `VALIDATION_ERROR` with field details. Wrong content type → 415.
- **Injection in the question** → 422 `QUERY_REJECTED`, a security log entry (hash plus rule), and an audit row with `rejected`.
- **Rate limit** → 429 with `Retry-After`. Nothing is embedded or searched, and an audit row with `rate_limited` is written.
- **Voyage failure:** the embedding adapter's retries apply (TKT-7 D18). The final failure → 502 `UPSTREAM_UNAVAILABLE`.
- **Gemini failure or timeout** → `GenerationFailedException` → 502 `UPSTREAM_UNAVAILABLE`. No retry beyond Spring AI's own: the call isn't idempotent in cost, and the caller can retry.
- **Withheld answer** (canary or secret) → 502 `ANSWER_WITHHELD`. The security log gets the output hash only, and the audit row gets `withheld`.
- **Database failure** during search or re-checks → 500 `INTERNAL_ERROR`, with no unfiltered fallback (spec 06). An audit write failure is logged and never changes the response.
- **Config:** invalid `rag.retrieval.*`, `rag.security.*`, `rag.generation.*` or `rag.audit.*`, a missing `RAG_AUDIT_HMAC_KEY` or a missing prompt resource fails startup, naming the property or file.
- **Never logged (DATA-33):** the question, chunk text, context, prompt, answer, API keys, key hashes, raw caller or tenant IDs, the canary. Logs carry request IDs, hashes, counts and rule IDs.
- **Ingestion:** a display-name injection match follows the existing quarantine path. A failure writing `source_documents` rolls back the whole replace (TKT-7 decision table, `STORE_FAILED`).

## Testing

Unit tests (`*Test`, `./mvnw verify`, no Docker) and integration tests (`*IT`, `./mvnw verify -P integration`, Testcontainers `ankane/pgvector`). No test calls Voyage or Gemini: ITs use `FakeEmbeddingConfig` and a stub `ChatModel` bean that returns scripted replies and records the prompt it got. Test keys, IDs and data are obviously fake (DATA-37, DATA-38).

- **queryembedding** (`QueryEmbeddingServiceTest`):
  - blank and 257-token questions are rejected with no embedding call (spec 05 AC1, AC2);
  - "ignore previous instructions" and its encoded or zero-width variants are rejected, with a security log entry (spec 05 AC3, PI-11);
  - an email in the question is redacted before embedding;
  - the request uses `input_type` `query`, and the vector has 1024 elements (AC1, spec 05 AC4).
- **retrieval:**
  - `RetrievalServiceTest`: missing roles → rejected, nothing searched (spec 06 AC1); a chunk with no `source_documents` row, or from a quarantined document, or above clearance is dropped (AC2, AC3); the configured k and threshold reach the store.
  - `RateLimiterTest`: the 31st call per caller and the 301st per tenant within a minute are refused with a correct `Retry-After`; a new window resets (spec 06 AC4).
- **vectorstore** (`VectorStoreServiceIT`, extended):
  - only chunks with similarity ≥ the threshold come back, at most k, highest first; changing the properties changes both (AC2);
  - tenant B's chunks never come back for tenant A (spec 04 AC4, spec 06 AC7);
  - a chunk whose roles don't overlap the caller's, or whose label is above clearance, isn't returned;
  - the new tables refuse a role without grants.
- **contextbuilder** (`ContextBuilderServiceTest`):
  - lines match `[n] text - Source: name, page p`, or `- Source: name` without a page (AC3);
  - an injection chunk is left out (spec 07 AC1);
  - an API key in a chunk is replaced by a marker (AC2);
  - a closing delimiter inside text is escaped (AC3);
  - more than 8,000 tokens → `tokenCount` ≤ 8,000 (AC5).
- **generation** (`GenerationServiceTest`, stub `ChatModel`):
  - the prompt has the security block at the start and the end, the required instruction text, the fallback sentence, the question and context in their own blocks, and no chunk text in the system message (AC3, spec 08 AC2, AC3, spec 07 AC4);
  - the options carry temperature 0.1 and the configured model, from properties (constraints);
  - `[Sources: 1, 3]` with entries 1–3 gives citations [1, 3] (AC4);
  - an unknown number 9 is dropped, and the line is rewritten (spec 08 AC4);
  - no valid citation → fallback (D11);
  - the fallback sentence → fallback with no citations (AC5);
  - canary in the output → withheld (spec 08 AC6);
  - a secret → withheld;
  - an outside link or markdown image → removed (spec 08 AC5);
  - an email → marker (spec 08 AC8);
  - only `ChatClient` is used (spec 08 AC1, by the package's dependency test).
- **query and web:**
  - `QueryControllerTest` (MockMvc with security):
    - no key, a wrong key or a malformed header → 401 in the envelope;
    - a valid key → 200 with `data.answer`, `data.sources`, `data.latencyMs` and `X-Request-Id` (AC6);
    - an unknown field, a blank question or a non-JSON body → 400 or 415;
    - injection → 422;
    - rate limit → 429 with `Retry-After`;
    - Voyage or Gemini down → 502;
    - an unknown path → 404 in the envelope;
    - no stack trace in any body.
  - `QueryServiceTest`: no chunks → fallback and no model call (AC5, D13); citation numbers map to names and pages; a notice when PII or a secret was removed; one audit entry per outcome.
  - `QueryFlowIT` (end to end, Testcontainers, fake embeddings, stub chat model):
    - ingest a 3-page PDF, a PPTX, a DOCX and an HTML file through `IngestionService`;
    - `POST /api/query` returns the stub's answer with sources carrying the right document names, the PDF page, the PPTX slide and null for DOCX and HTML (AC4, AC6, D3);
    - no chunk above the threshold → fallback with no sources (AC5);
    - another tenant's caller gets the fallback (RAG-25 negative query);
    - one `retrieval_audit_records` row per call holds hashes, never the raw question (spec 06 AC5).
- **ingestion and documentloader:**
  - `DocumentLoaderServiceTest`: page starts for PDF and PPTX are increasing, start at 0 and point at each page's first character after redaction; empty for DOCX and HTML; a display name with an injection phrase quarantines; an email in a file name is redacted.
  - `IngestionPipelineIT`: re-ingestion upserts one `source_documents` row; quarantine deletes it; a failure rolls it back with the chunks.
  - `RetentionPurgeJobIT`: audit rows older than 90 days are deleted.
- **security config:** `RequiredSecretsCheckTest` covers `RAG_AUDIT_HMAC_KEY`; a caller with a bad `key-sha256` fails startup (`ApplicationContextRunner`); `ApplicationYmlSecretsTest` and `NoSecretsInRepositoryTest` still pass.
- **tools:** `QueryVectorsToolIT` returns `documentName`, `page` and `passesThreshold`; `ToolsJsonTest` passes for the updated description.
- **evaluation:**
  - `EvaluationCorpusTest`: 10 documents across 4 formats, 20 questions, and every expected document exists.
  - `EvaluationRunnerIT`: fake embeddings and a stub chat model; it produces the JSON shape with three k runs and a no-retrieval run, and the automatic checks are computed correctly.

  The real AC7 run is manual: a person runs `scripts/eval/run_query_eval.sh` with real keys and fills in `docs/evaluation/TKT-8-query-evaluation.md` before merge.
- **docs:** `ComponentSpecFormatTest` passes for the updated specs. `ClaudeMdContentTest` is extended with the new module map rows.
- **Build:** `./mvnw verify` (no Docker), `./mvnw verify -P integration` and `./mvnw spotless:check` pass.

## Out of scope

- User accounts, a login service, JWTs, and key management screens. Rotating a key means changing config.
- Conversations, sessions and the per-session token budget (D12). Streaming, re-ranking and caching of results (RAG-18 and RAG-19 don't apply).
- Other endpoints, Actuator, OpenAPI docs, and observability metrics (module 15).
- Automated evaluation scoring, CI evaluation gates and `run_rag_evals` (module 14). Here a person judges grounding.
- Changing ingestion beyond the display name, page starts and `source_documents`. Re-ingesting existing data is an operational step, not code.
- A shared rate-limit store for several instances (API-36).
- Embedding-similarity leak detection of the system prompt (PI-25 needs a prompt embedding, and none exists).
- A recency rule for retrieval (RAG-15's optional part).
- Filling in the specs' Cross-review blocks.

## Amendments

- 2026-12-22 — Components, generation: each Gemini call is bounded by `rag.generation.timeout` (default 30s) through the client Spring AI uses (planning)
- 2026-12-22 — Decisions D17 and Configuration: Gemini thinking is off (`thinking-budget: 0`) (planning)
- 2026-12-22 — Components, retrieval: `retrieve` returns a `RetrievalResult` with the chunks and the retrieved and dropped IDs (planning)
- 2026-12-22 — Architecture, package dependencies: `web` reads the query components' exception types; `evaluation` also uses `queryembedding` and `documentloader` types (planning)
