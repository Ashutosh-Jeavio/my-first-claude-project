# RAG architecture, component specs, project bootstrap and tooling: design

## Summary for product

**What the customer can do**
- Here the "customer" is the capstone team. They get one shared starting point for building the question-answering system: a picture of the whole system, a written plan for each of its 8 parts, an empty project that builds, and written guidance for the AI assistant that helps them code.
- Developers can run three helper checks: one shows whether the document database is running and what it holds, one shows which embedding model is configured, and one runs a sample search against the stored documents.

**What they'll see**
- One diagram showing the 8 parts of the system and how information moves between them. One path takes documents in. The other answers a question.
- 8 written plans, one per part: loading documents, splitting them into passages, turning passages into searchable form, storing them, turning a question into searchable form, finding the best passages, assembling them into context, and writing the answer. Every plan has the same 7 headings and ends with a review box.
- A guidance file for the whole project and one for each part. It covers the versions in use, how to build and test, how to start the database, the default passage size, and the rule that the answer-writing model is only ever reached through the shared framework.
- Search results from the helper check come back as a short readable list. With nothing loaded yet, the list is empty.

**Rules and limits**
- Passwords and service keys are never written in any file. Each person supplies their own when running the project.
- Passages are 512 word-pieces long, with 50 shared between neighbours.
- The plans set these safety limits for later work:
  - A question can be up to about 256 word-pieces.
  - A user can make up to 30 searches a minute, and a whole team up to 300.
  - An answer can draw on up to 8,000 word-pieces of context, and a session on up to 50,000 in total.
- Stored passages are kept as long as their source document is kept. Activity records are kept for 90 days.
- Every plan must be reviewed by the other pair before it counts as done. Only that pair fills in the review box.

**Not included**
- None of the 8 parts is built yet. Nothing loads, searches or answers for real.
- No web interface or outside access, and no quality-evaluation runs.
- Filling in the review boxes is left to the pairs.

**Decisions that affect the product**
- The project stays on the older major version the ticket asked for. That version no longer gets free security fixes, so an upgrade will be needed later.
- Documents are turned into searchable form with the Voyage AI "3.5" model, at a size that keeps search fast. Changing it later means reprocessing stored documents.
- The AI assistant drafts the diagram and the 8 plans, and the pairs review and correct them. The pairs do not write them from scratch.
- The database start-up command is the one the ticket gave, plus a password supplied from the environment, because without one it won't start.

## Context

The repository `my-first-claude-project` holds only a README. This ticket lays the foundation for a spec-first RAG (retrieval-augmented generation) capstone. It delivers:
- the architecture;
- written specs for the 8 service components;
- a bootstrapped Spring Boot project that compiles with Spring AI, Spring Data JPA, PGVector and Tika;
- the CLAUDE.md hierarchy;
- three developer tools in `.claude/tools.json`.

It builds no ingestion, query, evaluation or API behaviour.

Fixed by the ticket:
- Java, Maven, Spring Boot 3.
- Gemini 2.5 Flash for generation and Voyage AI for embeddings, both through Spring AI.
- Secrets only from environment variables.
- Chunking defaults of 512 tokens with 50 overlap.
- The invariant "Never call the Gemini API directly - always go through Spring AI abstraction."

The ticket left the embedding model and its dimension to be decided. The vector table and `get_embedding_model_info` need them now, so this design fixes them.

The repo has no Project Context of its own (no CLAUDE.md, no `.claude/`). This ticket creates it. The org stack file `backend/java/springboot` applies, with the override recorded under Decisions.

## Repos

| Order | Repo | What changes | Stack |
|---|---|---|---|
| 1 | my-first-claude-project | Everything: Maven project, Voyage adapter, Flyway migration, tools, CLAUDE.md files, architecture diagram, 8 component specs. Docs repo. | `. → Spring Boot` |

## Decisions made during design

| # | Decision | Chosen | Why / notes |
|---|---|---|---|
| D1 | Who writes the diagram and the 8 specs | The coding agent drafts them. The other pair cross-reviews on the PR and fills in each spec's Cross-review block. | Only people can cross-review (AC2). The agent never fills in the Cross-review block. |
| D2 | 7-part SDD format | 1 Purpose & responsibility, 2 Interface, 3 Behaviour & rules, 4 Configuration, 5 Error handling, 6 Dependencies & data flow, 7 Acceptance criteria & test cases | The ticket names the format without defining it. |
| D3 | Spring Boot version | Spring Boot 3.5.x, Java 21, Spring AI 1.x | Ticket constraint. Overrides org rule SPRING-01 (Boot 4.2 / Java 25) by the human's choice. Boot 3.5's open-source support has ended: accepted risk (OSS-04), upgrade later. |
| D4 | Layout | One Maven module at the repo root. Base package `com.capstone.rag` with 8 component packages plus `config` and `tools`. Each component package has its own CLAUDE.md. | Matches the org package-by-feature layout. `groupId com.capstone`, `artifactId rag-system` (design call). |
| D5 | Embedding model | Voyage AI `voyage-3.5`, 1024 dimensions | Model from config. Changing the dimension needs a new migration and re-embedding. |
| D6 | Voyage through Spring AI | Small `VoyageEmbeddingModel` that implements Spring AI `EmbeddingModel` over Voyage's REST API | No official Spring AI Voyage module is known (the plan verifies this). Callers only ever see Spring AI's interface. |
| D7 | Tools runtime | One `tools` Spring profile with a command-line runner. `scripts/tools/*.sh` run the packaged app. `.claude/tools.json` points to the scripts. | One code path that uses the app's real DataSource, EmbeddingModel and VectorStore. |
| D8 | PGVector container | `docker run -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector`. Tests use the same image. | The AC's command can't start without a password. The image is kept as the ticket gives it (unmaintained, local dev only). |
| D9 | Vector schema | Flyway migration creates the `vector` extension and `document_chunks`. Spring AI `initialize-schema: false`, schema validation on. | Org rule SPRING-10 and the database conventions (plural snake_case table, `created_at`/`updated_at`). Design call. |
| D10 | Architecture diagram | Mermaid in `docs/architecture/rag-architecture.md` | GitHub renders it, and it is diffable. Design call. |
| D11 | RAG-10, RAG-11 (Chunking spec) | Overlap scan of the last 50 + first 50 tokens. Flag chunks above 5% injection-phrase density. | Org starting points. |
| D12 | RAG-21, RAG-22 (QueryEmbedding/Retrieval specs) | 30 queries/min per user, 300/min per tenant (429 on breach). Max query 256 tokens. | |
| D13 | PI-17, PI-02 (ContextBuilder/Generation specs) | Question ≤ 256 tokens. Context ≤ 8,000 tokens per turn. ≤ 50,000 tokens per session. Trust tiers: retrieved chunks low, user query low, system config medium. | |
| D14 | DATA-03 (VectorStore/Retrieval specs) | Chunks are kept for their source document's lifetime and deleted with it. Ingestion and retrieval audit logs are kept 90 days. | |
| D15 | Secrets | `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `PGVECTOR_URL`, `PGVECTOR_USER` and `PGVECTOR_PASSWORD`, all from env. Startup fails when one is missing (DATA-28). `.env.example` has placeholders only, and `.env*` is git-ignored. | AC4, AC6. |

## Architecture

```mermaid
flowchart LR
  subgraph Ingestion
    DL[DocumentLoader<br/>Tika] --> CH[Chunking<br/>512 / 50] --> EM[Embedding<br/>Voyage document] --> VS[(VectorStore<br/>PGVector document_chunks)]
  end
  subgraph Query
    QE[QueryEmbedding<br/>Voyage query] --> RT[Retrieval] --> CB[ContextBuilder] --> GN[Generation<br/>Gemini 2.5 Flash via Spring AI]
  end
  RT -- similarity search + filters --> VS
  EM -. Spring AI EmbeddingModel .-> VOY[[Voyage AI API]]
  QE -. Spring AI EmbeddingModel .-> VOY
  GN -. Spring AI ChatModel .-> GEM[[Gemini API]]
```

The diagram the coding agent writes in `docs/architecture/rag-architecture.md` shows at least this:
- all 8 components;
- the ingestion flow and the query flow;
- where Retrieval reads the VectorStore;
- the external systems (Voyage AI, Gemini, PostgreSQL + pgvector, Tika).

The source tree (repo root = app root):

```
pom.xml · mvnw · .mvn/ · .env.example · .gitignore · CLAUDE.md · README.md
.claude/tools.json
scripts/tools/check_pgvector.sh · get_embedding_model_info.sh · query_vectors.sh
docs/architecture/rag-architecture.md
docs/components/01-document-loader.md … 08-generation.md
src/main/java/com/capstone/rag/
  Application.java
  config/            RagProperties (validated @ConfigurationProperties)
  documentloader/ chunking/ embedding/ vectorstore/
  queryembedding/ retrieval/ contextbuilder/ generation/   each: CLAUDE.md + package-info.java
  embedding/         also VoyageEmbeddingModel, VoyageProperties, VoyageEmbeddingException
  tools/             CLAUDE.md, ToolsRunner (@Profile("tools")) + one class per tool
src/main/resources/application.yml · application-tools.yml
src/main/resources/db/migration/V1__create_document_chunks.sql
src/main/resources/db/rollback/V1__drop_document_chunks.sql
src/test/java/com/capstone/rag/…
```

## Components

- **pom.xml**
  - Spring Boot 3.5.x parent, `java.version` 21, Spring AI 1.x BOM.
  - Direct dependencies:
    - `spring-ai-starter-vector-store-pgvector`
    - `spring-ai-tika-document-reader`
    - `spring-ai-starter-model-google-genai` (Gemini 2.5 Flash)
    - `spring-boot-starter-data-jpa`
    - `postgresql`
    - `flyway-core`
    - `flyway-database-postgresql`
    - `spring-boot-starter-validation`
    - `spring-web` (RestClient for the adapter)
  - Test dependencies: `spring-boot-starter-test`, `spring-boot-testcontainers`, `testcontainers` `postgresql` + `junit-jupiter`.
  - Versions come only from the BOMs or properties (SPRING-11). Every version is checked against OSS-01..06 and its license against OSS-16..27.
  - The plan confirms the exact Spring AI 1.x artifact names, and that the Google GenAI (Gemini API-key) starter exists in the chosen 1.x release. If it doesn't, that's a design question to raise, not a silent switch.
  - Spotless with google-java-format (SPRING-13). Maven wrapper committed.
- **config/RagProperties**: `@ConfigurationProperties("rag")`, `@Validated` record. It holds:
  - `chunking.size` (512), `chunking.overlap` (50);
  - `embedding.provider` (`voyage-ai`), `embedding.model` (`voyage-3.5`), `embedding.dimensions` (1024);
  - `embedding.voyage.base-url` (`https://api.voyageai.com/v1`), `embedding.voyage.api-key` (`${VOYAGE_API_KEY}`).

  A blank required value fails startup, and the message names the property, never its value.
- **embedding/VoyageEmbeddingModel**: implements Spring AI `EmbeddingModel`.
  - `call(EmbeddingRequest)` posts `{input, model, input_type, output_dimension}` to `POST /embeddings` with `Authorization: Bearer <key>` over HTTPS. It maps the response's `data[].embedding` to `Embedding`s in index order, and `usage.total_tokens` to the response metadata.
  - `input_type` defaults to `document`. `VoyageEmbeddingOptions` (implements `EmbeddingOptions`) lets a caller pass `query`.
  - `dimensions()` returns the configured 1024.
  - Uses a `RestClient` with connect and read timeouts. Non-2xx or malformed responses → `VoyageEmbeddingException` (status code and a short reason, never the key or the request body).
  - It is the app's only `EmbeddingModel` bean, so the PGVector store uses it.
- **Persistence**
  - `V1__create_document_chunks.sql`: `CREATE EXTENSION IF NOT EXISTS vector`, then `document_chunks` with these columns:
    - `id uuid primary key`
    - `content text not null`
    - `metadata jsonb not null default '{}'`
    - `embedding vector(1024) not null`
    - `created_at timestamptz not null default now()`
    - `updated_at timestamptz not null default now()`

    The index is `idx_document_chunks_embedding USING hnsw (embedding vector_cosine_ops)`.
  - The rollback script drops the table. The extension stays.
  - `spring.ai.vectorstore.pgvector`: `table-name: document_chunks`, `initialize-schema: false`, `schema-validation: true`, `dimensions: 1024`, `distance-type: COSINE_DISTANCE`, `index-type: HNSW`.
  - `spring.jpa.hibernate.ddl-auto: validate`.
  - Spring AI upserts don't update `updated_at`. That's acceptable at this stage, and the VectorStore spec notes it.
- **application.yml**
  - Datasource from `${PGVECTOR_URL}`, `${PGVECTOR_USER}` and `${PGVECTOR_PASSWORD}`.
  - `spring.ai.google.genai.api-key: ${GEMINI_API_KEY}`, chat model `gemini-2.5-flash`.
  - The `rag.*` defaults above.
  - No secret values anywhere. No defaults for secrets.
- **tools/**: `ToolsRunner` is active only under the `tools` profile.
  - `application-tools.yml` sets `spring.main.web-application-type: none` and logs to stderr only.
  - It reads `--tool=<name>` and its arguments, runs `CheckPgvectorTool`, `EmbeddingModelInfoTool` or `QueryVectorsTool`, prints one JSON object to stdout, and exits with the tool's code.
  - Queries use bound parameters only (never SQL built from input).
- **scripts/tools/*.sh**
  - Load `.env` if present.
  - Build the jar with `./mvnw -q -DskipTests package` when it's missing.
  - Run `java -jar target/rag-system-*.jar --spring.profiles.active=tools --tool=<name> [--query=… --top-k=…]`, passing each argument as its own quoted value.
  - Run under Git Bash on Windows.
- **.claude/tools.json**: the 3 entries (see Interfaces).
- **CLAUDE.md (root)**, which contains:
  - stack and versions (Java 21, Spring Boot 3.5.x, Spring AI 1.x, PostgreSQL + pgvector, Voyage `voyage-3.5`/1024, Gemini 2.5 Flash, Tika);
  - Maven commands (`./mvnw verify`, `./mvnw spotless:apply`, `./mvnw -DskipTests package`, the tool scripts);
  - PGVector Docker setup (D8);
  - Spring AI config keys, each shown only as `${ENV_VAR}` references;
  - a module map (each package → its role → its spec file);
  - chunking defaults of 512 tokens with 50 overlap;
  - the verbatim invariant "Never call the Gemini API directly - always go through Spring AI abstraction.";
  - a pointer to `.claude/tools.json`.
- **CLAUDE.md (per component package and `tools/`)**: the component's role, a link to its spec, allowed and forbidden dependencies (e.g. only `generation` may use `ChatModel`/`ChatClient`; nobody calls Voyage or Gemini over raw HTTP except `VoyageEmbeddingModel`), and the security rules from its spec.
- **docs/components/NN-<component>.md**: one spec per component, with the 7 parts of D2 followed by:

  ```
  ## Cross-review
  - Author pair:
  - Reviewer pair:
  - Date:
  - Outcome: (approved / changes requested)
  - Notes:
  ```

  Left blank by the agent. Each spec must contain at least the following:
  1. **DocumentLoader**: Tika-based extraction through Spring AI's document reader. Source allowlist, source identity and checksum checks, rejection of failed extraction, an ingestion audit record, and hidden-text and metadata scanning (RAG-01..05, 07, 08). PII and secret redaction before chunking (DATA-13).
  2. **Chunking**: 512 tokens with 50 overlap. Full-text and per-chunk injection scan (RAG-06). Overlap-span scan of the last 50 + first 50 tokens (RAG-10). Flag above 5% injection-phrase density (RAG-11). Quarantine of flagged chunks (RAG-13).
  3. **Embedding**: `EmbeddingModel` with `input_type=document`, batch limits, and embeddings treated as being as sensitive as the source text (DATA-13).
  4. **VectorStore**: the `document_chunks` schema. Required metadata `tenant_id`, `sensitivity_label` and `allowed_roles`, with a chunk missing any of them rejected (RAG-04). No other PII in metadata (DATA-14). Chunks deleted with their source document (DATA-03). Protection equal to the primary store (DATA-08).
  5. **QueryEmbedding**: `input_type=query`. Query injection scan before the store (RAG-20). Reject above 256 tokens (RAG-22).
  6. **Retrieval**: tenant, sensitivity and role filters inside the search call (RAG-14). Post-retrieval re-checks (RAG-15, RAG-17). 30/min per user and 300/min per tenant → 429 (RAG-21). Retrieval audit log (RAG-23) kept 90 days with security-log controls (RAG-24, DATA-03).
  7. **ContextBuilder**: rescan of the top-N before injection (RAG-16). PII and secret scan of chunks (DATA-12). Isolation delimiters and no interpolation into instructions (PI-12, PI-13). Context at most 8,000 tokens per turn (PI-17). Trust tiers from D13 (PI-02).
  8. **Generation**: Gemini 2.5 Flash only through Spring AI `ChatClient`/`ChatModel` (the invariant). Hardening instruction at the start and end (PI-14, PI-15). Response validator (PI-20, PI-21). Output scans and canary token (PI-23, PI-24). Question at most 256 tokens and session at most 50,000 tokens (PI-17). Output redaction (DATA-11). No raw prompt or response logging (DATA-33).
- **.env.example, .gitignore, README.md**: the placeholders, `.env*` and key files ignored with `target/`, and a short README that points to CLAUDE.md.

## Interfaces

One repo, so there are no interfaces between repos. The interfaces this ticket defines:

**`.claude/tools.json`**
```json
{
  "tools": [
    { "name": "check_pgvector",
      "description": "Report whether PostgreSQL + pgvector is reachable, its versions, and stats for each table.",
      "command": "scripts/tools/check_pgvector.sh",
      "input_schema": { "type": "object", "properties": {}, "additionalProperties": false } },
    { "name": "get_embedding_model_info",
      "description": "Return the configured embedding provider, model and dimensions, and the vector table's dimension.",
      "command": "scripts/tools/get_embedding_model_info.sh",
      "input_schema": { "type": "object", "properties": {}, "additionalProperties": false } },
    { "name": "query_vectors",
      "description": "Embed a query through Spring AI and return the nearest chunks from document_chunks.",
      "command": "scripts/tools/query_vectors.sh",
      "input_schema": { "type": "object",
        "properties": { "query": { "type": "string", "minLength": 1 },
                        "topK": { "type": "integer", "minimum": 1, "maximum": 20, "default": 5 } },
        "required": ["query"], "additionalProperties": false } }
  ]
}
```

**Tool output (stdout, one JSON object)**

| Tool | Success (exit 0) | Failure |
|---|---|---|
| check_pgvector | `{"status":"UP","postgresVersion":"…","pgvectorVersion":"…","tables":[{"name":"document_chunks","rowCount":0,"totalSize":"…","indexes":["…"]}]}` | `{"status":"DOWN","error":"<reason, no credentials>"}`, exit 1 |
| get_embedding_model_info | `{"provider":"voyage-ai","model":"voyage-3.5","dimensions":1024,"tableDimensions":1024,"apiKeyConfigured":true}` | `tableDimensions: null` plus `"error"` if the DB is unreachable, exit 1 |
| query_vectors | `{"query":"…","topK":5,"results":[{"id":"…","score":0.83,"content":"<first 500 chars>","metadata":{…}}]}`. Empty store → `"results":[]` | Bad input (empty, over 256 tokens, topK out of range) → `{"error":{"code":"VALIDATION_ERROR","message":"…"}}`, exit 2. Voyage or DB failure → `{"error":{"code":"…","message":"…"}}`, exit 1 |

Rules for the table above:
- Tokens are counted with Spring AI's `JTokkitTokenCountEstimator`.
- `score` is cosine similarity, from 0 to 1, highest first.

**Voyage API, as the adapter uses it**: `POST {base-url}/embeddings` with body `{"input":[…],"model":"voyage-3.5","input_type":"document"|"query","output_dimension":1024}`. The response is `{"data":[{"embedding":[…],"index":n}],"usage":{"total_tokens":n}}`.

**Env vars**: `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `PGVECTOR_URL` (e.g. `jdbc:postgresql://localhost:5432/postgres` in `.env.example`), `PGVECTOR_USER`, `PGVECTOR_PASSWORD`.

## Data flow

- **Build**: `./mvnw verify` compiles, runs Spotless and the tests, and starts a Testcontainers `ankane/pgvector`. Flyway applies V1, and the context loads against it.
- **check_pgvector**: script → app (`tools` profile) → DataSource → `SELECT version()`, `extversion` from `pg_extension`, and row counts, sizes and indexes for the public tables (catalog queries, no user input) → JSON.
- **get_embedding_model_info**: script → app → `RagProperties` (provider, model, dimensions, whether a key is present) plus the `document_chunks.embedding` column's declared dimension from the catalog → JSON.
- **query_vectors**: script → app → validate the input → `VoyageEmbeddingModel` (`input_type=query`) through Spring AI → `PgVectorStore.similaritySearch(SearchRequest(query, topK))` → JSON.
- **Future runtime flows** (specs only): the ingestion flow and the query flow from the Architecture diagram.

## Error handling

- Missing or blank required config or secret: startup fails with a binding/validation error that names the property. The value is never printed (DATA-28, DATA-33).
- Voyage: timeouts, non-2xx responses and malformed bodies → `VoyageEmbeddingException`, with no key, request body or full response in the message or logs.
- Database unreachable: tools return their failure JSON with exit 1. The error text is the driver's reason with the URL credentials stripped.
- Tool input invalid: exit 2 with a `VALIDATION_ERROR`, before any external call.
- No HTTP API exists in this ticket. The org API, error-envelope and SPRING-05..09 rules apply to the later tickets that add endpoints, and the specs say so.

## Testing

All through `./mvnw verify`, which needs Docker. No test calls a real external service, and test secrets are obviously fake (`test-voyage-key`, `test-gemini-key`).
- **ApplicationContextIT**: the context starts against a Testcontainers `ankane/pgvector` container (password from the container). Flyway V1 applied. PgVectorStore schema validation passes. Covers AC3.
- **VoyageEmbeddingModelTest**: against a stubbed HTTP server (`MockRestServiceServer`). Checks the request body and headers for `document` and `query` input types, 1024-dim mapping in index order, and the non-2xx/timeout/malformed → `VoyageEmbeddingException` cases without the key in the message.
- **RagPropertiesTest**: valid defaults bind (512/50, voyage-3.5/1024). A blank key fails binding.
- **Tool tests**, against the container, each with a fake `EmbeddingModel` bean (fixed 1024-dim vectors). Cover AC5:
  - check_pgvector reports UP with `document_chunks` stats, and DOWN with exit 1 when the DB is stopped or unreachable.
  - get_embedding_model_info returns voyage-ai/voyage-3.5/1024 with `tableDimensions` 1024 and no key in the output.
  - query_vectors returns `[]` on an empty store and the inserted row after an insert. Rejects an empty or over-256-token query and an out-of-range topK with exit 2.
- **ComponentSpecFormatTest**: the 8 spec files exist. Each has the 7 part headings in order and a `## Cross-review` section. The architecture doc names all 8 components and has a Mermaid block. Covers AC1 and AC2 structure; the cross-review itself is human.
- **ClaudeMdContentTest**: root CLAUDE.md contains the invariant verbatim, the docker command, `512` and `50`, a module map entry per package, and only `${…}` references for Spring AI keys. Each component package has a CLAUDE.md. Covers AC4.
- **NoSecretsInRepositoryTest**: scans tracked text files (excluding `target/` and git-ignored files) for known key formats: Voyage `pa-…`, Google `AIza…`, `ghp_`, `AKIA`, `sk-`, PEM private-key headers, and credentialed JDBC URLs. Also checks `.gitignore` covers `.env*`. Covers AC6.
- `./mvnw spotless:check` passes.

## Out of scope

- Implementing any component's logic: document loading, chunking, the embedding pipeline, storing chunks, query embedding beyond the tool, retrieval filters, context building, prompts and generation.
- HTTP endpoints, authentication, rate limiting in code, and the API/error-envelope layer.
- Evaluation and the `run_rag_evals` tool (`.claude/superpowers.json`, module 14).
- Filling in any spec's Cross-review block (the pairs do this).
- Upgrading to Spring Boot 4 / Spring AI 2 (D3's accepted risk).
- A docker-compose file or a maintained pgvector image (D8).
