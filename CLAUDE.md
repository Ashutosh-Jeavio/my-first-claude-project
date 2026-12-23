# CLAUDE.md

Spec-first RAG capstone. Read the component's spec before writing its code.
Architecture: `docs/architecture/rag-architecture.md`.

## Stack
- Java 21, Maven (committed wrapper), Spring Boot 3.5.x, Spring AI 1.1.x
- PostgreSQL + pgvector, Flyway, Spring Data JPA
- Embeddings: Voyage AI `voyage-3.5`, 1024 dimensions
- Generation: Gemini 2.5 Flash
- Text extraction: Apache Tika

## Maven commands
- `./mvnw verify`: build and unit tests (no Docker)
- `./mvnw verify -P integration`: all tests (needs Docker)
- `./mvnw spotless:apply`: format before committing
- `./mvnw -DskipTests package`: build the jar
- `java -jar target/rag-system-*.jar`: apply migrations and start

## PGVector (Docker)
```bash
docker run -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector
```

Set `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `RAG_AUDIT_HMAC_KEY` (at least 32 random bytes),
`PGVECTOR_URL`, `PGVECTOR_USER` and `PGVECTOR_PASSWORD` in
the environment or in a git-ignored `.env` (see `.env.example`). Startup fails when one is missing.
The app reads the environment only; the tool scripts also load `.env`.

## Spring AI config keys
```yaml
spring.ai.google.genai.api-key: ${GEMINI_API_KEY}
spring.ai.google.genai.chat.options.model: gemini-2.5-flash
rag.embedding.voyage.api-key: ${VOYAGE_API_KEY}
spring.datasource.url: ${PGVECTOR_URL}
spring.datasource.username: ${PGVECTOR_USER}
spring.datasource.password: ${PGVECTOR_PASSWORD}
spring.ai.vectorstore.pgvector.table-name: document_chunks
spring.ai.vectorstore.pgvector.dimensions: 1024
rag.embedding.model: voyage-3.5
rag.embedding.dimensions: 1024
rag.embedding.batch.max-inputs: 128
rag.embedding.batch.max-tokens: 100000
rag.embedding.retry.max-attempts: 3
rag.embedding.retry.initial-backoff: 1s
rag.ingestion.connectors: []
rag.ingestion.max-file-size: 25MB
rag.ingestion.max-extracted-chars: 5000000
rag.ingestion.max-batch-size: 50
rag.ingestion.retention.period: 90d
rag.ingestion.retention.cron: "0 30 3 * * *"
rag.screening.phone-default-region: IN
spring.ai.google.genai.chat.options.temperature: 0.1
spring.ai.google.genai.chat.options.max-output-tokens: 1024
spring.ai.google.genai.chat.options.thinking-budget: 0
spring.ai.retry.max-attempts: 3
rag.retrieval.top-k: 5
rag.retrieval.similarity-threshold: 0.75
rag.retrieval.rate-limit.per-caller: 30
rag.retrieval.rate-limit.per-tenant: 300
rag.generation.max-context-tokens: 8000
rag.generation.timeout: 30s
rag.security.callers: []
rag.audit.hmac-key: ${RAG_AUDIT_HMAC_KEY}
rag.web.cors.allowed-origins: []
rag.evaluation.mode: full
```

## Querying
`POST /api/query` answers from the ingested documents. Every call needs an API key.

1. `scripts/new_api_key.sh` prints a new key and its SHA-256. Give the key to the caller and put the
   hash in `RAG_CALLER_<ID>_KEY_SHA256`.
2. Add the caller under `rag.security.callers` (`id`, `key-sha256`, `tenant-id`, `clearance`,
   `roles`). With no callers every request gets 401.
3. Call it:
```bash
curl -s http://localhost:8080/api/query -H "Authorization: Bearer $RAG_API_KEY" \
  -H "Content-Type: application/json" -d '{"question":"How many days of leave do I get?"}'
```

Documents ingested before this change have no `source_documents` row and are not returned:
re-ingest them.

`scripts/eval/run_query_eval.sh` runs the evaluation with real keys; see
`docs/evaluation/TKT-8-query-evaluation.md`.

## Module map
All under `com.capstone.rag`.

| Package | Role | Spec |
|---|---|---|
| `documentloader` | Load and extract documents | `docs/components/01-document-loader.md` |
| `chunking` | Split and screen text | `docs/components/02-chunking.md` |
| `embedding` | Voyage embeddings | `docs/components/03-embedding.md` |
| `vectorstore` | Store and search chunks | `docs/components/04-vector-store.md` |
| `queryembedding` | Screen and embed questions | `docs/components/05-query-embedding.md` |
| `retrieval` | Filtered search | `docs/components/06-retrieval.md` |
| `contextbuilder` | Assemble model context | `docs/components/07-context-builder.md` |
| `generation` | Answer with Gemini | `docs/components/08-generation.md` |
| `ingestion` | Run the ingestion pipeline | `docs/specs/TKT-7-document-ingestion-pipeline-design.md` |
| `screening` | Injection, hidden-text and PII screening | `docs/specs/TKT-7-document-ingestion-pipeline-design.md` |
| `query` | `POST /api/query` and the retrieval audit | `docs/specs/TKT-8-query-pipeline-design.md` |
| `security` | API-key authentication | `docs/specs/TKT-8-query-pipeline-design.md` |
| `web` | Envelope, errors, request ID, CORS | `docs/specs/TKT-8-query-pipeline-design.md` |
| `evaluation` | Query evaluation and document loading (`eval` profile) | `docs/specs/TKT-8-query-pipeline-design.md` |
| `tools` | Read-only developer tools | `.claude/tools.json` |
| `config` | Shared typed settings | none |

## Chunking defaults
512 tokens with 50 overlap (`rag.chunking.size`, `rag.chunking.overlap`).

## Invariants
- Never call the Gemini API directly - always go through Spring AI abstraction.
- Only `VoyageEmbeddingModel` calls Voyage over HTTP; the evaluation sidecar (`eval/sidecar`) may too, for scoring only.
- Secrets come from environment variables and are never written to a file or a log.
- The schema changes only through Flyway migrations.
- Constructor injection only; `@ConfigurationProperties` records are `@Validated`.
- Once endpoints exist, SPRING-05 to SPRING-09 and the org error envelope apply.

## Tools
Declared in `.claude/tools.json`; run under Git Bash on Windows.
- `scripts/tools/check_pgvector.sh`
- `scripts/tools/get_embedding_model_info.sh`
- `scripts/tools/query_vectors.sh --query=<text> --top-k=<n>`
- `scripts/tools/inspect_chunks.sh --document-id=<64 hex> --limit=<n>`
- `scripts/tools/run_ingestion_test.sh --test-class=<Name>` (runs Maven, then reads the reports)
- `scripts/tools/run_rag_evals.sh --dataset=<path>` (needs a running app; calls paid services)

## Evaluation
The sidecar in `eval/sidecar` (Python 3.13) scores the app's answers with RAGAS and a Claude judge
and applies the gate. Set it up with a virtual environment in `eval/sidecar/.venv`, then, with that
environment's Python, `pip install --require-hashes -r eval/sidecar/requirements.txt`. Its tests are
`python -m pytest eval/sidecar`.

- `python eval/sidecar/ragas_eval.py evaluate [--dataset <path>] [--label <text>] [--enforce-gate]`
- `python eval/sidecar/ragas_eval.py score --answers <answers.json> [--enforce-gate]`
- `python eval/sidecar/ragas_eval.py compare --baseline <metrics.json> --baseline <metrics.json> --candidate <metrics.json>`
- `scripts/eval/run_full_eval.sh [--overlap=<n>] [--label=<text>] [--enforce-gate]` loads the test
  documents, starts the app with `eval-api`, evaluates it and stops it.
- `eval/sidecar/create_reader.py` creates the read-only database login `rag_eval_reader`.

Variables: `ANTHROPIC_API_KEY` and `VOYAGE_API_KEY`; `RAG_EVAL_API_URL`, `RAG_EVAL_API_KEY`,
`RAG_EVAL_DB_URL`, `RAG_EVAL_DB_USER` and `RAG_EVAL_DB_PASSWORD` for the running app and its
database; `RAG_CALLER_RAG_EVAL_KEY_SHA256` for the `eval-api` profile. `run_full_eval.sh` makes the
last two groups itself.

See `docs/evaluation/TKT-9-rag-evaluation.md` and `docs/evaluation/rag-diagnosis.md`.

## No Docker
The integration tests can't run without Docker. A throwaway local profile with Spring AI's
`SimpleVectorStore` is possible for experiments, but it is not built or supported for tests.
