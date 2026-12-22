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

Set `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `PGVECTOR_URL`, `PGVECTOR_USER` and `PGVECTOR_PASSWORD` in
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
```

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
| `tools` | Read-only developer tools | `.claude/tools.json` |
| `config` | Shared typed settings | none |

## Chunking defaults
512 tokens with 50 overlap (`rag.chunking.size`, `rag.chunking.overlap`).

## Invariants
- Never call the Gemini API directly - always go through Spring AI abstraction.
- Only `VoyageEmbeddingModel` calls Voyage over HTTP.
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

## No Docker
The integration tests can't run without Docker. A throwaway local profile with Spring AI's
`SimpleVectorStore` is possible for experiments, but it is not built or supported for tests.
