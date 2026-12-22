# RAG architecture, component specs, Spring Boot project and tooling: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver the spec-first RAG foundation: a Mermaid architecture diagram, 8 seven-part component specs, a Spring Boot 3.5 / Java 21 Maven project that builds with Spring AI, Spring Data JPA, PGVector and Tika, the CLAUDE.md hierarchy, and three developer tools in `.claude/tools.json`.

**Architecture:** One Maven module at the repo root (`com.capstone:rag-system`), base package `com.capstone.rag`, one package per RAG component (each with its own `CLAUDE.md`) plus `config` and `tools`. Voyage AI embeddings go through a small `VoyageEmbeddingModel` that implements Spring AI's `EmbeddingModel`. A Flyway migration owns the `document_chunks` table, and Spring AI's `PgVectorStore` reads it with schema creation off. The three tools run as a `tools` Spring profile (`ApplicationRunner`) wrapped by `scripts/tools/*.sh`.

**Tech Stack:** Java 21, Maven wrapper, Spring Boot 3.5.16, Spring AI 1.1.8, Spring Data JPA, Flyway, PostgreSQL + pgvector (`ankane/pgvector`), Apache Tika (via Spring AI), Voyage AI `voyage-3.5`, Gemini 2.5 Flash (Spring AI Google GenAI), JUnit 5, Testcontainers, Spotless (google-java-format), Mermaid.

**Spec:** `docs/specs/TKT-6-rag-architecture-foundation-design.md` (approved at commit `ec7d162e69aa540d95dd8c9016449955378b3bc6`). Executors read it together with this plan.

## Repo map

| Order | Repo | Tasks | What changes |
|---|---|---|---|
| 1 | my-first-claude-project | 1–11 | Everything: Maven project, Voyage adapter, Flyway migration, tools, architecture diagram, 8 component specs, CLAUDE.md files. Docs repo. |

## Global Constraints

Every task's requirements include these (values copied from the design and ticket).

- Java 21, Maven through the committed wrapper (`./mvnw`), Spring Boot 3.5.x (3.5.16 at planning time), Spring AI 1.x (1.1.8). `groupId` `com.capstone`, `artifactId` `rag-system`, base package `com.capstone.rag`.
- Generation is Gemini 2.5 Flash only through Spring AI (`ChatClient`/`ChatModel`). The invariant is written verbatim: `Never call the Gemini API directly - always go through Spring AI abstraction.`
- Embeddings are Voyage AI `voyage-3.5`, 1024 dimensions, through a class implementing Spring AI `EmbeddingModel`. It is the app's only `EmbeddingModel` bean.
- Secrets come only from env vars: `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `PGVECTOR_URL`, `PGVECTOR_USER`, `PGVECTOR_PASSWORD`. No defaults for them, no values in any file. Startup fails when one is missing or blank, and no message prints a value.
- Chunking defaults: 512 tokens, 50 overlap.
- PGVector container command: `docker run -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector`. Tests use the same image through Testcontainers.
- Table `document_chunks`: `id uuid` primary key, `content text`, `metadata jsonb`, `embedding vector(1024)`, `created_at` and `updated_at` `timestamptz`, HNSW cosine index `idx_document_chunks_embedding`. Schema comes only from Flyway (`initialize-schema: false`, `ddl-auto: validate`).
- Security values fixed by the design (they appear in the specs): RAG-10 scan the last 50 + first 50 tokens at each chunk boundary; RAG-11 flag above 5% injection-phrase density; RAG-21 30 queries/min per user and 300/min per tenant (429); RAG-22 max query 256 tokens; PI-17 question 256 tokens, context 8,000 tokens per turn, 50,000 tokens per session; PI-02 retrieved chunks low, user query low, system config medium; DATA-03 chunks kept for their source document's life, audit logs 90 days.
- No test calls a real external service. Test secrets are obviously fake: `test-voyage-key`, `test-gemini-key`. Tests that need Docker are named `*IT` (failsafe); the rest are `*Test` (surefire).
- Code style: constructor injection only, `@ConfigurationProperties` records marked `@Validated`, no field `@Autowired`, versions only from the BOMs or `pom.xml` properties, `./mvnw spotless:apply` before every commit (SPRING-03, 04, 11, 13). No commented-out code, no magic numbers (named constants).
- Implementing component logic, HTTP endpoints, authentication, rate limiting in code and evaluation are out of scope. Never fill in a spec's Cross-review block.

## Review Focus

Inputs and conditions the spec implies but its listed tests would not exercise. Each line has a test in the task that owns the code.

1. `query_vectors` given a non-integer `--top-k`, a whitespace-only query, or non-ASCII text (`café ☕ 検索`): expected a `VALIDATION_ERROR` JSON with exit 2 for the first two and a normal result for the third, never a stack trace (Task 6).
2. Voyage replies with fewer or more embeddings than inputs, embeddings out of index order, or wrong-sized vectors: expected `VoyageEmbeddingException`, never an `IndexOutOfBounds` or a silently misordered result (Task 3).
3. The database is stopped or unreachable when any tool runs: expected failure JSON and exit 1, with the driver's reason and no credentials (Tasks 5–6).
4. An empty `input` list reaches `VoyageEmbeddingModel`: expected an empty response and no HTTP call (Task 3).
5. Shell scripts checked out on Windows with CRLF line endings, or a query containing quotes, spaces, `$` or backticks: expected the script still runs and the argument reaches the app verbatim (Task 7: `.gitattributes`, `"$@"`, a test on line endings and quoting).

## Dependency check (done at planning time)

All versions were looked up on Maven Central and OSV on 2026-12-22. Task 1 re-checks them before the pom is committed. New dependencies for the PR description:

| Dependency | Version | License | Note |
|---|---|---|---|
| spring-boot-starter-parent | 3.5.16 | Apache-2.0 | Latest 3.5.x. Boot 3.5 open-source support has ended; the upgrade risk is already accepted in the ADR (OSS-04). |
| spring-ai-bom + spring-ai starters/modules (`spring-ai-starter-vector-store-pgvector`, `spring-ai-tika-document-reader`, `spring-ai-starter-model-google-genai`, `spring-ai-model`, `spring-ai-commons`, `spring-ai-vector-store`, `spring-ai-pgvector-store`) | 1.1.8 | Apache-2.0 | Latest 1.x. All artifacts confirmed on Maven Central. The BOM has no Voyage module (hence the adapter, D6). The four non-starter artifacts are declared because the code imports their classes directly (OSS-11). |
| spring-boot-starter-data-jpa, -validation, -json, spring-web, spring-boot-starter-test, spring-boot-testcontainers | from the Boot BOM | Apache-2.0 | `spring-web` provides `RestClient`. |
| org.postgresql:postgresql | 42.7.15 (override) | BSD-2-Clause | The Boot BOM's 42.7.11 has a High advisory (GHSA-j92g-9f8w-j867, fixed in 42.7.12), so the version is overridden (OSS-02). |
| com.fasterxml.jackson (BOM property) | 2.21.10 (override) | Apache-2.0 | The Boot BOM's 2.21.4 has High advisories in `jackson-databind` fixed in 2.21.7 and later (OSS-02). |
| flyway-core, flyway-database-postgresql | 11.7.2 (Boot BOM) | Apache-2.0 | No advisory found. |
| org.testcontainers:postgresql, junit-jupiter | 1.21.4 (Boot BOM) | MIT | Test scope. |
| com.diffplug.spotless:spotless-maven-plugin | 3.12.0 | Apache-2.0 | Build plugin. Formatter: google-java-format. |

Known and accepted (OSS-03, Moderate): GHSA-549f-4rpc-3rw9 affects `spring-web` 6.2.19 (MVC/WebFlux data-binding `Errors`). It does not affect this app: it uses only `RestClient` and has no web layer, and Boot 3.5 gets no further 6.2.x fix. The coding agent records this in `interactions` and the PR description. Transitive findings from `mvn dependency:tree` + OSV that are High or Critical are handled per OSS-02.

## Plan notes

- **No Project Context.** The repo has no CLAUDE.md or `.claude/` yet (this ticket creates them), so precedence is: the ADR, then the org stack file `backend/java/springboot` with SPRING-01 overridden by the human's Boot 3 choice, then the `design/` conventions.
- **Spring rules that don't apply yet.** There is no HTTP layer, so SPRING-05 to SPRING-09 (request records, error advice, request ID, CORS, springdoc) apply to later tickets. The component specs say so.
- **Config split (design tree vs Components list).** The design lists both `RagProperties` holding `embedding.voyage.*` and a `VoyageProperties` file in `embedding/`. To avoid a `config` ↔ `embedding` package cycle, `RagProperties` holds `chunking` and `embedding.{provider,model,dimensions}`, and `VoyageProperties` (package `embedding`) binds `rag.embedding.voyage.*`. The property keys are exactly the design's.
- **Query input type.** `PgVectorStore.similaritySearch` embeds the query text itself with default options (`document`). `query_vectors` must use `input_type=query`, so it wraps the `EmbeddingModel` in a small `QueryInputEmbeddingModel` and builds its own `PgVectorStore` over it. The `PgVectorStore` and the Spring AI interfaces are still the path, as the design says.
- **Tools profile is lazy and read-only.** `application-tools.yml` sets lazy initialization, turns Flyway and schema validation off, and sets `ddl-auto: none`. Without that, a stopped database would stop the app before a tool could print its `DOWN` JSON. Migrations run only in the normal profile.
- **Open risk for the executor.** HNSW needs pgvector 0.5.0 or later. If the `ankane/pgvector` image fails the migration on `USING hnsw`, stop and raise a design question (D8/D9); do not switch images or index types silently.

---

## Repo 1: my-first-claude-project

### Task 1 [my-first-claude-project]: Maven project, repo hygiene and the secret scan

**Files:**
- Create: `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`
- Create: `src/main/java/com/capstone/rag/Application.java`
- Create: `.gitignore`, `.gitattributes`, `.env.example`, `README.md`
- Test: `src/test/java/com/capstone/rag/NoSecretsInRepositoryTest.java`

**Interfaces:**
- Produces: `com.capstone.rag.Application` (`@SpringBootApplication @ConfigurationPropertiesScan`, `public static void main(String[] args)`); the build conventions (surefire runs `*Test`, failsafe runs `*IT`, `spotless:check` bound to `process-sources`); the jar `target/rag-system-0.0.1-SNAPSHOT.jar` that the tool scripts use.

- [ ] **Step 1: Generate the wrapper and write the pom**

  Download a start.spring.io Maven skeleton into a new empty temp directory outside the repo (`curl https://start.spring.io/starter.zip -d type=maven-project -d language=java -d bootVersion=3.5.16 -d javaVersion=21 -d groupId=com.capstone -d artifactId=rag-system -d packageName=com.capstone.rag`), unzip it there, and copy only `mvnw`, `mvnw.cmd` and `.mvn/` into the repo root. If start.spring.io is unreachable, run `mvn -N wrapper:wrapper -Dmaven=3.9.9` instead. Then `git update-index --chmod=+x mvnw` after it is added. Write `pom.xml` yourself:
  - Parent `spring-boot-starter-parent` 3.5.16; properties `java.version` 21, `spring-ai.version` 1.1.8, `postgresql.version` 42.7.15, `jackson-bom.version` 2.21.10, `spotless.version` 3.12.0, each override with a one-line XML comment giving the advisory from the Dependency check table.
  - `dependencyManagement` imports `org.springframework.ai:spring-ai-bom:${spring-ai.version}`.
  - Dependencies: the Spring AI artifacts, Boot starters, `spring-web`, `postgresql`, `flyway-core`, `flyway-database-postgresql` and the test dependencies, all exactly as in the Dependency check table. No version on any of them except through the BOMs and the properties above.
  - Plugins: `spring-boot-maven-plugin`; `maven-failsafe-plugin` with the `integration-test` and `verify` goals; `spotless-maven-plugin` with `googleJavaFormat` for `src/**/*.java` and the `check` goal bound to `process-sources`.
  - Before committing, re-check each direct dependency's resolved version on OSV (`https://api.osv.dev/v1/query`, ecosystem `Maven`) and its license on Maven Central. Anything High or Critical is replaced or raised as a question (OSS-02); keep the OSS-03 note above.
  - Write `Application.java` so the module compiles and `spring-boot:repackage` has a main class.

- [ ] **Step 2: Write the failing tests**

```java
class NoSecretsInRepositoryTest {

  private static final List<Pattern> SECRET_FORMATS = List.of(
      Pattern.compile("\\bpa-[A-Za-z0-9_-]{20,}"),                 // Voyage-style key
      Pattern.compile("AIza[0-9A-Za-z_-]{35}"),                    // Google API key
      Pattern.compile("\\bghp_[A-Za-z0-9]{36}"),                   // GitHub token
      Pattern.compile("\\bAKIA[0-9A-Z]{16}"),                      // AWS access key id
      Pattern.compile("\\bsk-[A-Za-z0-9]{20,}"),                   // generic secret key
      Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----"),       // PEM private key
      Pattern.compile("jdbc:[a-z0-9]+://[^\\s/:@]+:[^\\s/@]+@"));  // credentialed JDBC URL

  @Test
  void noFileThatWouldBeCommittedContainsAKnownSecretFormat() { /* scan committableFiles() */ }

  @Test
  void gitignoreCoversEnvFilesKeyFilesAndBuildOutput() {
    // .gitignore lines include: ".env*", "!.env.example", "target/", "*.pem", "*.key"
  }
}
```

  `committableFiles()` runs `git ls-files --cached --others --exclude-standard -z` in the project root (tracked files plus new files that are not ignored, which is exactly what would be committed) and fails the test with a clear message if `git` can't be run. A file is skipped as binary when its first 8,000 bytes contain a NUL or it isn't valid UTF-8. A failure names the file, the line number and the pattern, never the matched text. Keep the regexes free of any string that matches them (this plan and the test file are scanned too).

- [ ] **Step 3: Run the tests to verify they fail**

  Run: `./mvnw -q test -Dtest=NoSecretsInRepositoryTest`
  Expected: `gitignoreCoversEnvFilesKeyFilesAndBuildOutput` FAILS (no `.gitignore` yet); the scan test passes.

- [ ] **Step 4: Add the repo hygiene files**
  - `.gitignore`: the five lines from the test plus `.idea/`, `*.iml`, `.vscode/`, `logs/`, `*.log`.
  - `.gitattributes`: `* text=auto`, `*.sh text eol=lf`, `mvnw text eol=lf`, `*.cmd text eol=crlf`.
  - `.env.example`: the five variable names with placeholders only: `VOYAGE_API_KEY=changeme`, `GEMINI_API_KEY=changeme`, `PGVECTOR_URL=jdbc:postgresql://localhost:5432/postgres`, `PGVECTOR_USER=postgres`, `PGVECTOR_PASSWORD=changeme`.
  - `README.md`: what the repo is (one paragraph), and a pointer to `CLAUDE.md` for commands and rules. No values.

- [ ] **Step 5: Run the build to verify it passes**

  Run: `./mvnw spotless:apply && ./mvnw verify`
  Expected: BUILD SUCCESS, both tests pass, all Spring AI, JPA, PGVector and Tika dependencies resolved (AC3 on a clean checkout).

- [ ] **Step 6: Commit**

```bash
git add pom.xml mvnw mvnw.cmd .mvn .gitignore .gitattributes .env.example README.md src
git commit -m "build: bootstrap Spring Boot 3.5 Maven project with secret scan"
```

### Task 2 [my-first-claude-project]: Typed configuration

**Files:**
- Create: `src/main/java/com/capstone/rag/config/RagProperties.java`
- Create: `src/main/java/com/capstone/rag/embedding/VoyageProperties.java`
- Test: `src/test/java/com/capstone/rag/config/RagPropertiesTest.java`
- Test: `src/test/java/com/capstone/rag/embedding/VoyagePropertiesTest.java`

**Interfaces:**
- Produces:
  - `RagProperties(Chunking chunking, Embedding embedding)` with `Chunking(int size, int overlap)` and `Embedding(String provider, String model, int dimensions)`. `@ConfigurationProperties("rag") @Validated`, constraints `@NotNull`/`@Valid` on the nested records, `@Min(1)` on `size` and `dimensions`, `@Min(0)` on `overlap`, `@NotBlank` on the strings.
  - `VoyageProperties(String baseUrl, String apiKey, Duration connectTimeout, Duration readTimeout)`. `@ConfigurationProperties("rag.embedding.voyage") @Validated`, `@NotBlank` on both strings, `@Pattern(regexp = "^https://\\S+$")` on `baseUrl` (HTTPS only), `@DefaultValue("5s")` on `connectTimeout`, `@DefaultValue("30s")` on `readTimeout`.

- [ ] **Step 1: Write the failing tests**

  Both test classes use `ApplicationContextRunner` with a `@EnableConfigurationProperties(<the record>)` configuration and `withPropertyValues(...)`. A helper `mentionsProperty(Throwable failure, String property)` compares the failure's root message with hyphens removed and lower-cased, so it doesn't depend on Boot printing kebab-case or camelCase.
  - `RagPropertiesTest.bindsTheDefaults`: with `rag.chunking.size=512`, `rag.chunking.overlap=50`, `rag.embedding.provider=voyage-ai`, `rag.embedding.model=voyage-3.5`, `rag.embedding.dimensions=1024` the bound values equal them.
  - `RagPropertiesTest.blankModelFailsAndNamesTheProperty`: `rag.embedding.model=` fails; the message mentions `rag.embedding.model`.
  - `RagPropertiesTest.negativeOverlapFails`: `rag.chunking.overlap=-1` fails.
  - `VoyagePropertiesTest.bindsValuesAndTimeoutDefaults`: base URL `https://api.voyageai.com/v1`, key `test-voyage-key` bind; `connectTimeout` is 5 seconds and `readTimeout` 30 seconds.
  - `VoyagePropertiesTest.blankApiKeyFailsWithoutPrintingAValue`: `rag.embedding.voyage.api-key=` fails; the message mentions `rag.embedding.voyage.api-key`.
  - `VoyagePropertiesTest.plainHttpBaseUrlFails`: `http://api.voyageai.com/v1` fails (every external call is HTTPS).

- [ ] **Step 2: Run the tests to verify they fail**

  Run: `./mvnw -q test -Dtest='RagPropertiesTest,VoyagePropertiesTest'`
  Expected: compilation FAILS ("cannot find symbol RagProperties").

- [ ] **Step 3: Implement the two records** with the signatures and constraints above (`@ConfigurationPropertiesScan` on `Application` already registers them).

- [ ] **Step 4: Run the tests to verify they pass**

  Run: `./mvnw spotless:apply && ./mvnw -q test -Dtest='RagPropertiesTest,VoyagePropertiesTest'`
  Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat(config): add validated RagProperties and VoyageProperties"
```

### Task 3 [my-first-claude-project]: Voyage embedding adapter

**Files:**
- Create: `src/main/java/com/capstone/rag/embedding/VoyageEmbeddingModel.java`
- Create: `src/main/java/com/capstone/rag/embedding/VoyageEmbeddingOptions.java`
- Create: `src/main/java/com/capstone/rag/embedding/VoyageEmbeddingException.java`
- Create: `src/main/java/com/capstone/rag/embedding/VoyageEmbeddingConfig.java`
- Test: `src/test/java/com/capstone/rag/embedding/VoyageEmbeddingModelTest.java`

**Interfaces:**
- Consumes: `RagProperties` and `VoyageProperties` (Task 2).
- Produces:
  - `public class VoyageEmbeddingModel implements org.springframework.ai.embedding.EmbeddingModel` with `public VoyageEmbeddingModel(RestClient restClient, RagProperties properties, VoyageProperties voyage)`, `EmbeddingResponse call(EmbeddingRequest request)`, `float[] embed(Document document)`, `int dimensions()` (returns the configured 1024, never calls Voyage).
  - `public final class VoyageEmbeddingOptions implements EmbeddingOptions` with `enum InputType { DOCUMENT, QUERY }`, `static VoyageEmbeddingOptions document()`, `static VoyageEmbeddingOptions query()`, `InputType inputType()`; `getModel()` and `getDimensions()` return `null`.
  - `public class VoyageEmbeddingException extends RuntimeException` with constructors `(String message)` and `(String message, Throwable cause)`.
  - `@Configuration class VoyageEmbeddingConfig` with `@Bean VoyageEmbeddingModel voyageEmbeddingModel(RestClient.Builder builder, RagProperties properties, VoyageProperties voyage)`: builds the `RestClient` with the base URL and, through `ClientHttpRequestFactoryBuilder.detect()` and `ClientHttpRequestFactorySettings`, the connect and read timeouts from `VoyageProperties`.

- [ ] **Step 1: Write the failing tests**

  The tests build `RestClient.Builder builder = RestClient.builder().baseUrl("https://voyage.test/v1")`, bind it with `MockRestServiceServer.bindTo(builder).build()`, and construct the model with `builder.build()`, a `RagProperties` for `voyage-3.5`/1024 and a `VoyageProperties` with key `test-voyage-key`. A helper `vector(float first)` returns a 1024-element array.
  - `sendsDocumentRequestWithBearerHeader`: expect `POST https://voyage.test/v1/embeddings`, header `Authorization` = `Bearer test-voyage-key`, JSON body `{"input":["a","b"],"model":"voyage-3.5","input_type":"document","output_dimension":1024}`; the response has two 1024-element embeddings; the result has two `Embedding`s.
  - `queryOptionsSendQueryInputType`: with `VoyageEmbeddingOptions.query()` the body has `"input_type":"query"`.
  - `mapsEmbeddingsInIndexOrder`: the response lists `index` 1 before `index` 0; `getResults().get(0).getOutput()[0]` equals the vector with `index` 0, and each `Embedding.getIndex()` matches its position.
  - `copiesUsageTotalTokensIntoMetadata`: `usage.total_tokens` 7 gives `getMetadata().getUsage().getTotalTokens()` equal to 7.
  - `non2xxThrowsWithoutKeyOrBody`: a 500 response with body `boom-body` throws `VoyageEmbeddingException`; its message contains `500` and neither `test-voyage-key` nor `boom-body`.
  - `malformedBodyThrows`: a 200 with `not json` throws `VoyageEmbeddingException`.
  - `wrongEmbeddingCountThrows`: two inputs, one embedding returned.
  - `wrongVectorSizeThrows`: one embedding with 3 elements.
  - `timeoutThrows`: `andRespond` replaced by `withException(new SocketTimeoutException("read timed out"))` throws `VoyageEmbeddingException` whose cause is that exception.
  - `emptyInputMakesNoHttpCall`: `call` with an empty list returns an empty response and `server.verify()` passes with no expectations set.
  - `dimensionsReturnsTheConfiguredValue`: `1024`, no HTTP expectation.

- [ ] **Step 2: Run the tests to verify they fail**

  Run: `./mvnw -q test -Dtest=VoyageEmbeddingModelTest`
  Expected: compilation FAILS.

- [ ] **Step 3: Implement the adapter**

  Post the body above with `restClient.post().uri("/embeddings")`; read `data[].embedding` + `index` and `usage.total_tokens` into a private record, order by `index`, check count and vector size against the request and `dimensions()`, and build `EmbeddingResponse(embeddings, new EmbeddingResponseMetadata("voyage-3.5", new DefaultUsage(total, 0, total)))` (use the configured model name). `input_type` is `document` unless the request's options are a `VoyageEmbeddingOptions`. Catch `RestClientException` (including `ResourceAccessException`) and parsing failures and rethrow `VoyageEmbeddingException` with only the status code and a short reason; never put the key, the request body or the response body in a message or a log. `embed(Document)` calls `call` with `document.getText()`. Confirm the `EmbeddingModel` method set against the 1.1.8 sources before writing (the interface has abstract `call`, `embed(Document)`).

- [ ] **Step 4: Run the tests to verify they pass**

  Run: `./mvnw spotless:apply && ./mvnw -q test -Dtest=VoyageEmbeddingModelTest`
  Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat(embedding): add Voyage AI EmbeddingModel adapter"
```

### Task 4 [my-first-claude-project]: Persistence, application config and the context test

**Files:**
- Create: `src/main/resources/application.yml`
- Create: `src/main/resources/db/migration/V1__create_document_chunks.sql`
- Create: `src/main/resources/db/rollback/V1__drop_document_chunks.sql`
- Create: `src/test/java/com/capstone/rag/support/IntegrationTest.java`
- Create: `src/test/java/com/capstone/rag/support/PgVectorContainerConfig.java`
- Test: `src/test/java/com/capstone/rag/ApplicationContextIT.java`
- Test: `src/test/java/com/capstone/rag/ApplicationYmlSecretsTest.java`

**Interfaces:**
- Consumes: `VoyageEmbeddingModel` bean (Task 3), `RagProperties`, `VoyageProperties`.
- Produces:
  - Test support `@IntegrationTest` (meta-annotation: `@SpringBootTest` with `properties` setting `PGVECTOR_URL=jdbc:postgresql://localhost:5432/unused`, `PGVECTOR_USER=test`, `PGVECTOR_PASSWORD=test`, `VOYAGE_API_KEY=test-voyage-key`, `GEMINI_API_KEY=test-gemini-key`, plus `@Import(PgVectorContainerConfig.class)`). `PgVectorContainerConfig` is a `@TestConfiguration(proxyBeanMethods = false)` with `@Bean @ServiceConnection PostgreSQLContainer<?>` for `DockerImageName.parse("ankane/pgvector").asCompatibleSubstituteFor("postgres")`. The service connection overrides the datasource, so the placeholder values are never used.
  - Table `document_chunks` and the Spring AI / JPA / Flyway settings every later task relies on.

- [ ] **Step 1: Write the failing tests**
  - `ApplicationYmlSecretsTest.eachRequiredSecretIsAnUnresolvedPlaceholderWithoutItsEnvVar`: load `application.yml` with `YamlPropertySourceLoader` into a `MockEnvironment` (so the machine's real env vars never leak in), then for each pair (`spring.datasource.url` / `PGVECTOR_URL`, `spring.datasource.username` / `PGVECTOR_USER`, `spring.datasource.password` / `PGVECTOR_PASSWORD`, `rag.embedding.voyage.api-key` / `VOYAGE_API_KEY`, `spring.ai.google.genai.api-key` / `GEMINI_API_KEY`) assert `environment.getProperty(key)` throws `IllegalArgumentException` whose message contains the variable name.
  - `ApplicationContextIT` (`@IntegrationTest`), autowiring `ApplicationContext` and `JdbcTemplate`:
    - `contextStartsAgainstTheContainer` (autowiring succeeds).
    - `flywayAppliedV1`: `select count(*) from flyway_schema_history where version = '1' and success` is 1.
    - `vectorExtensionIsInstalled`: `select extversion from pg_extension where extname = 'vector'` is not null.
    - `documentChunksHasTheDesignedColumns`: `information_schema.columns` lists `id, content, metadata, embedding, created_at, updated_at` for `document_chunks`.
    - `embeddingColumnIs1024Dimensions`: `select atttypmod from pg_attribute where attrelid = to_regclass('document_chunks') and attname = 'embedding'` is 1024.
    - `hnswCosineIndexExists`: `select indexdef from pg_indexes where indexname = 'idx_document_chunks_embedding'` contains `hnsw` and `vector_cosine_ops`.
    - `voyageIsTheOnlyEmbeddingModel`: `context.getBeansOfType(EmbeddingModel.class)` has one entry and it is a `VoyageEmbeddingModel`.
    - `vectorStoreIsPgVector`: the `VectorStore` bean is a `PgVectorStore`.
    - `geminiChatModelIsWired`: `context.getBeanProvider(ChatModel.class).getIfAvailable()` is not null (no call is made).

- [ ] **Step 2: Run the tests to verify they fail**

  Run: `./mvnw -q verify -Dtest=ApplicationYmlSecretsTest -Dit.test=ApplicationContextIT`
  Expected: FAIL (no `application.yml`, no migration).

- [ ] **Step 3: Write `application.yml`**

  Exactly these keys (no secret values, no defaults for secrets): `spring.datasource.{url,username,password}` = `${PGVECTOR_URL}`, `${PGVECTOR_USER}`, `${PGVECTOR_PASSWORD}`; `spring.jpa.hibernate.ddl-auto: validate`; `spring.jpa.open-in-view: false`; `spring.ai.google.genai.api-key: ${GEMINI_API_KEY}`; `spring.ai.google.genai.chat.options.model: gemini-2.5-flash`; `spring.ai.vectorstore.pgvector` with `table-name: document_chunks`, `initialize-schema: false`, `schema-validation: true`, `dimensions: 1024`, `distance-type: COSINE_DISTANCE`, `index-type: HNSW`; `rag.chunking.size: 512`, `rag.chunking.overlap: 50`; `rag.embedding.{provider: voyage-ai, model: voyage-3.5, dimensions: 1024}`; `rag.embedding.voyage.base-url: https://api.voyageai.com/v1`, `rag.embedding.voyage.api-key: ${VOYAGE_API_KEY}`. Confirm the two `spring.ai.google.genai` key names against the 1.1.8 autoconfigure sources (prefixes `spring.ai.google.genai` and `spring.ai.google.genai.chat`) and fix the file, not the test, if they differ.

- [ ] **Step 4: Write the migration and the rollback**

  `V1__create_document_chunks.sql`: `CREATE EXTENSION IF NOT EXISTS vector;`, then `CREATE TABLE document_chunks` with `id uuid PRIMARY KEY`, `content text NOT NULL`, `metadata jsonb NOT NULL DEFAULT '{}'::jsonb`, `embedding vector(1024) NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`, `updated_at timestamptz NOT NULL DEFAULT now()`, then `CREATE INDEX idx_document_chunks_embedding ON document_chunks USING hnsw (embedding vector_cosine_ops);`. `db/rollback/V1__drop_document_chunks.sql` drops the index and the table and leaves the extension. The rollback folder is outside Flyway's `db/migration` location, so Flyway never runs it. If HNSW is unsupported by the image, follow the open-risk note above.

- [ ] **Step 5: Run the tests to verify they pass**

  Run: `./mvnw spotless:apply && ./mvnw verify`
  Expected: BUILD SUCCESS (Docker running). The context test covers AC3's Spring AI, JPA and PGVector wiring against a real container.

- [ ] **Step 6: Commit**

```bash
git add src
git commit -m "feat(vectorstore): add Flyway document_chunks migration and app config"
```

### Task 5 [my-first-claude-project]: Tools runtime, check_pgvector and get_embedding_model_info

**Files:**
- Create: `src/main/java/com/capstone/rag/tools/DeveloperTool.java`, `ToolResult.java`, `ToolsRunner.java`, `ErrorText.java`, `CheckPgvectorTool.java`, `EmbeddingModelInfoTool.java`
- Modify: `src/main/java/com/capstone/rag/Application.java` (exit code in `main`)
- Create: `src/main/resources/application-tools.yml`
- Test: `src/test/java/com/capstone/rag/tools/ErrorTextTest.java`, `ToolsRunnerTest.java`, `CheckPgvectorToolDownTest.java`, `EmbeddingModelInfoToolDownTest.java`, `CheckPgvectorToolIT.java`, `EmbeddingModelInfoToolIT.java`

**Interfaces:**
- Consumes: `RagProperties`, `VoyageProperties`, `JdbcTemplate`, `@IntegrationTest` (Task 4).
- Produces:
  - `public interface DeveloperTool { String name(); ToolResult run(ApplicationArguments arguments); }`
  - `public record ToolResult(int exitCode, Map<String, Object> body)`
  - `@Component @Profile("tools") public class ToolsRunner implements ApplicationRunner, ExitCodeGenerator` with an `@Autowired` constructor `(List<DeveloperTool> tools, ObjectMapper objectMapper)` and a package-private one `(…, PrintStream stdout)` for tests. It selects the tool by `--tool=<name>`, prints exactly one compact JSON line to stdout, and keeps the tool's exit code. An unknown or missing `--tool` is exit 2 with `{"error":{"code":"VALIDATION_ERROR","message":"…"}}`. An exception from a tool is caught and becomes `{"error":{"code":"TOOL_FAILED","message":<redacted>}}`, exit 1, never a stack trace.
  - `final class ErrorText { static String redact(String message) }`: replaces credentials inside `://user:pass@` URLs and `password=`, `pwd=`, `api-key=`, `apikey=`, `token=` values with `***`; a null message becomes `unknown error`.
  - `@Component CheckPgvectorTool(JdbcTemplate)`, name `check_pgvector`; `@Component EmbeddingModelInfoTool(JdbcTemplate, RagProperties, VoyageProperties)`, name `get_embedding_model_info`. Success and failure JSON exactly as the design's Tool output table.
  - Tool beans are always present (not profile-bound); only `ToolsRunner` is.

- [ ] **Step 1: Write the failing tests**
  - `ErrorTextTest`: build the input by concatenation so the test source holds no credentialed URL (`"jdbc:postgresql://" + "someone:hunter2" + "@db.local/rag"`); `redact` removes `hunter2` and keeps the host; `password=abc` becomes `password=***`; null gives `unknown error`.
  - `ToolsRunnerTest` (no Spring): a stub `DeveloperTool` named `echo` returning exit 0 with body `{"ok":true}`; running with `--tool=echo` prints one line `{"ok":true}` to the injected `PrintStream` and `getExitCode()` is 0; `--tool=nope` and a missing `--tool` give exit 2 with code `VALIDATION_ERROR`; a tool that throws a `RuntimeException` whose message holds `password=abc` gives exit 1, code `TOOL_FAILED`, a message without `abc`; in every case the output has exactly one line and parses as JSON.
  - `CheckPgvectorToolDownTest` and `EmbeddingModelInfoToolDownTest` (no Docker): a `JdbcTemplate` over a `DriverManagerDataSource` for `jdbc:postgresql://localhost:1/none`. `check_pgvector` returns exit 1 with `status` `DOWN` and a non-blank `error`. `get_embedding_model_info` returns exit 1 with `tableDimensions` null, `error` present, and `provider`/`model`/`dimensions` still filled in.
  - `CheckPgvectorToolIT` (`@IntegrationTest`): exit 0, `status` `UP`, `postgresVersion` starts with `PostgreSQL`, `pgvectorVersion` not blank, `tables` has an entry named `document_chunks` with `rowCount` 0, a `totalSize` and `indexes` containing `idx_document_chunks_embedding`; after inserting one row through `JdbcTemplate` the `rowCount` is 1.
  - `EmbeddingModelInfoToolIT` (`@IntegrationTest`): body equals `provider` `voyage-ai`, `model` `voyage-3.5`, `dimensions` 1024, `tableDimensions` 1024, `apiKeyConfigured` true; the serialized JSON does not contain `test-voyage-key`.

- [ ] **Step 2: Run the tests to verify they fail**

  Run: `./mvnw -q verify -Dtest='ErrorTextTest,ToolsRunnerTest,*DownTest' -Dit.test='CheckPgvectorToolIT,EmbeddingModelInfoToolIT'`
  Expected: compilation FAILS.

- [ ] **Step 3: Implement the runtime and the two tools**
  - `CheckPgvectorTool`: `select version()`, `select extversion from pg_extension where extname = 'vector'` (missing extension means `DOWN` with `error` "pgvector extension not installed"), then for each table in schema `public` (names read from `information_schema.tables`, quoted through a small `quoteIdentifier` helper) the exact `count(*)`, `pg_size_pretty(pg_total_relation_size(...))` and the index names from `pg_indexes`. Catch `DataAccessException` and return `DOWN` with `ErrorText.redact(rootCauseMessage)`, exit 1. No user input reaches SQL.
  - `EmbeddingModelInfoTool`: `select atttypmod from pg_attribute where attrelid = to_regclass('document_chunks') and attname = 'embedding'` (no table gives `tableDimensions` null and exit 0); on `DataAccessException` null plus `error`, exit 1. `apiKeyConfigured` is `!voyage.apiKey().isBlank()`; the key itself is never in the body.
  - `Application.main`: after `SpringApplication.run`, `if (context.getEnvironment().matchesProfiles("tools")) System.exit(SpringApplication.exit(context));`.
  - `application-tools.yml`: `spring.main.web-application-type: none`, `spring.main.banner-mode: off`, `spring.main.lazy-initialization: true`, `spring.flyway.enabled: false`, `spring.jpa.hibernate.ddl-auto: none`, `spring.ai.vectorstore.pgvector.schema-validation: false`.

- [ ] **Step 4: Run the tests to verify they pass**

  Run: `./mvnw spotless:apply && ./mvnw verify`
  Expected: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat(tools): add tools runner, check_pgvector and get_embedding_model_info"
```

### Task 6 [my-first-claude-project]: query_vectors tool

**Files:**
- Create: `src/main/java/com/capstone/rag/tools/QueryVectorsTool.java`, `QueryInputEmbeddingModel.java`
- Create: `src/test/java/com/capstone/rag/support/FakeEmbeddingConfig.java`
- Test: `src/test/java/com/capstone/rag/tools/QueryVectorsToolIT.java`

**Interfaces:**
- Consumes: `DeveloperTool`, `ToolResult`, `ErrorText` (Task 5), `VoyageEmbeddingOptions`, `VoyageEmbeddingException` (Task 3), `RagProperties`.
- Produces:
  - `@Component QueryVectorsTool(JdbcTemplate jdbcTemplate, EmbeddingModel embeddingModel, RagProperties properties)`, name `query_vectors`; constants `MAX_QUERY_TOKENS = 256`, `DEFAULT_TOP_K = 5`, `MAX_TOP_K = 20`, `CONTENT_PREVIEW_CHARS = 500`. Arguments: `--query=<text>` and `--top-k=<n>`.
  - `final class QueryInputEmbeddingModel implements EmbeddingModel` with constructor `(EmbeddingModel delegate)`; every `call` is forwarded with `VoyageEmbeddingOptions.query()`.
  - Test support `FakeEmbeddingConfig`: a `@TestConfiguration` with a `@Primary` fake `EmbeddingModel` (extends `AbstractEmbeddingModel`). It returns a deterministic 1024-element vector from the text (`v[i] = (float) Math.sin(text.hashCode() + i)`), has `dimensions()` of 1024, records every call's options and a call count, and can be told to throw `VoyageEmbeddingException("boom")`.

- [ ] **Step 1: Write the failing tests** (`@IntegrationTest` plus `@Import(FakeEmbeddingConfig.class)`; arguments built with `new DefaultApplicationArguments("--query=hello", "--top-k=3")`)
  - `emptyStoreReturnsEmptyResults`: exit 0, body has `query`, `topK` 5 and `results` empty.
  - `returnsTheNearestChunkFirst`: add documents `alpha chunk` and `beta chunk` through the `VectorStore` bean; querying `alpha chunk` gives `results.get(0).content` equal to `alpha chunk`, `score` greater than 0.99, a non-blank `id`, and `metadata` present; with `--top-k=1` the list has one entry.
  - `embedsTheQueryWithTheQueryInputType`: the fake saw a `VoyageEmbeddingOptions` whose `inputType()` is `QUERY`.
  - `contentIsTruncatedTo500Characters`: a 600-character chunk comes back with `content` length 500.
  - `validationErrorsExitWith2BeforeAnyEmbeddingCall`: an empty query, a whitespace-only query, `"token ".repeat(300)`, `--top-k=0`, `--top-k=21` and `--top-k=abc` each give exit 2, code `VALIDATION_ERROR`, and the fake's call count stays 0.
  - `unicodeQueryIsAccepted`: `café ☕ 検索` gives exit 0 and a body that serializes to valid JSON.
  - `embeddingFailureExitsWith1`: the fake set to throw gives exit 1, code `EMBEDDING_FAILED`, and a message without a stack trace.
  - `databaseFailureExitsWith1`: a tool built over a `JdbcTemplate` for `jdbc:postgresql://localhost:1/none` gives exit 1, code `DATABASE_UNAVAILABLE`.

- [ ] **Step 2: Run the tests to verify they fail**

  Run: `./mvnw -q verify -Dit.test=QueryVectorsToolIT`
  Expected: compilation FAILS.

- [ ] **Step 3: Implement `QueryVectorsTool` and `QueryInputEmbeddingModel`**

  Validate first: read `--query` (blank gives error), count tokens with `new JTokkitTokenCountEstimator().estimate(query)` against `MAX_QUERY_TOKENS`, parse `--top-k` as an integer in `1..MAX_TOP_K`. Then build `PgVectorStore.builder(jdbcTemplate, new QueryInputEmbeddingModel(embeddingModel))` with `vectorTableName("document_chunks")`, `dimensions(properties.embedding().dimensions())`, `initializeSchema(false)` and `vectorTableValidationsEnabled(false)`, and run `similaritySearch(SearchRequest.builder().query(query).topK(topK).build())`. Map each `Document` to `{id, score, content (first 500 chars), metadata}`. Catch `VoyageEmbeddingException` (code `EMBEDDING_FAILED`) and `DataAccessException` (code `DATABASE_UNAVAILABLE`), exit 1, message through `ErrorText.redact`. The query text is only ever a bound value.

- [ ] **Step 4: Run the tests to verify they pass**

  Run: `./mvnw spotless:apply && ./mvnw verify`
  Expected: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat(tools): add query_vectors tool with query-typed embeddings"
```

### Task 7 [my-first-claude-project]: Tool scripts, tools.json and stderr logging

**Files:**
- Create: `scripts/tools/_common.sh`, `scripts/tools/check_pgvector.sh`, `scripts/tools/get_embedding_model_info.sh`, `scripts/tools/query_vectors.sh`
- Create: `.claude/tools.json`
- Create: `src/main/resources/logback-spring.xml`
- Test: `src/test/java/com/capstone/rag/tools/ToolsJsonTest.java`

**Interfaces:**
- Consumes: the jar and the `tools` profile (Tasks 1, 5, 6).
- Produces: the three tool entries in the design's Interfaces section, verbatim (names, descriptions, `command` paths, `input_schema`). Scripts take the tool's arguments as `--query=<text> --top-k=<n>` and pass them on as `"$@"`.

- [ ] **Step 1: Write the failing test**

  `ToolsJsonTest` reads `.claude/tools.json` with Jackson:
  - `declaresTheThreeToolsWithExistingScripts`: names are exactly `check_pgvector`, `get_embedding_model_info`, `query_vectors`; each has a non-blank `description`, an `input_schema` of type `object`, and a `command` that points at an existing file under `scripts/tools/`; `query_vectors` has `required` equal to `["query"]` and `topK` with `minimum` 1, `maximum` 20, `default` 5.
  - `scriptsHaveUnixLineEndingsAndQuoteTheirArguments`: no script contains `\r`; each tool script (not `_common.sh`) calls `run_tool` and passes `"$@"`; none contains `eval`.

- [ ] **Step 2: Run the test to verify it fails**

  Run: `./mvnw -q test -Dtest=ToolsJsonTest`
  Expected: FAIL (file not found).

- [ ] **Step 3: Write the scripts, `tools.json` and the logback file**
  - `_common.sh` defines `run_tool <name> "$@"`: `cd` to the repo root (from `$(dirname "$0")/../..`), `set -a; . ./.env; set +a` when `.env` exists, build the jar with `./mvnw -q -DskipTests package` (stdout to stderr) when `target/rag-system-*.jar` is missing, then run `java -jar "$jar" --spring.profiles.active=tools --tool=<name> "$@"` capturing stdout. When stdout is empty (the app failed to start, for example a missing env var), print `{"error":{"code":"STARTUP_FAILED","message":"The app failed to start. Check the environment variables listed in CLAUDE.md. Details are on stderr."}}` and keep a non-zero exit code. Otherwise print the captured JSON and keep the app's exit code. Each tool script is `#!/usr/bin/env bash`, `set -euo pipefail`, sources `_common.sh` and calls `run_tool <name> "$@"`. Set the executable bit in git (`git update-index --chmod=+x`).
  - `.claude/tools.json`: copied from the design's Interfaces section.
  - `logback-spring.xml`: a `<springProfile name="tools">` block with a `ConsoleAppender` whose `<target>` is `System.err`, root level WARN; the default profile keeps Spring Boot's normal console logging.

- [ ] **Step 4: Run the test to verify it passes**

  Run: `./mvnw -q test -Dtest=ToolsJsonTest`
  Expected: PASS.

- [ ] **Step 5: Smoke-test the scripts against a real container (manual, Git Bash)**

  Export the five env vars in the shell (`PGVECTOR_PASSWORD` set to a throwaway local value, the Voyage and Gemini keys left as the word `changeme`); never write them to a tracked file. Run:
  1. `docker run -d --name rag-pgvector -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector`, then `./mvnw -q -DskipTests package` and `java -jar target/rag-system-*.jar` once (applies the Flyway migration and exits).
  2. `scripts/tools/check_pgvector.sh` prints one JSON line with `"status":"UP"` and a `document_chunks` entry, exit 0.
  3. `scripts/tools/get_embedding_model_info.sh` prints `voyage-ai`, `voyage-3.5`, `1024`, `tableDimensions` 1024, exit 0.
  4. an empty `--query=`, and a `--query` holding double quotes, a dollar sign and a backtick together with `--top-k=abc`, each print a `VALIDATION_ERROR` JSON, exit 2 (the text reaches the app intact, with no shell expansion). A real query needs a real Voyage key from the developer's own environment; do that only if one is available, and never paste a key anywhere.
  5. `docker stop rag-pgvector`, then `scripts/tools/check_pgvector.sh` prints `"status":"DOWN"` with no credentials in the message, exit 1. `unset VOYAGE_API_KEY` and run any script: `STARTUP_FAILED` JSON, non-zero exit. Then `docker rm -f rag-pgvector`.
  Expected: every line above holds, and stdout carries exactly one JSON line each time. If a step fails, fix the code and re-run; do not weaken the check.

- [ ] **Step 6: Commit**

```bash
git add scripts .claude/tools.json src
git commit -m "feat(tools): add tool scripts, tools.json and stderr logging"
```

### Task 8 [my-first-claude-project]: Architecture diagram

**Files:**
- Create: `docs/architecture/rag-architecture.md`
- Test: `src/test/java/com/capstone/rag/docs/ArchitectureDocTest.java`

**Interfaces:**
- Produces: the diagram the specs and `CLAUDE.md` link to.

- [ ] **Step 1: Write the failing test**

  `ArchitectureDocTest` (reads `docs/architecture/rag-architecture.md`):
  - `containsAMermaidBlockNamingAllEightComponents`: a fenced block starting ```` ```mermaid ```` exists, and the text inside that block contains each of `DocumentLoader`, `Chunking`, `Embedding`, `VectorStore`, `QueryEmbedding`, `Retrieval`, `ContextBuilder`, `Generation`.
  - `showsTheExternalSystemsInsideTheDiagram`: the block also contains `Voyage AI`, `Gemini`, `PostgreSQL`, `Tika`.
  - `hasIngestionAndQuerySections`: headings `## Ingestion flow` and `## Query flow` exist, and the query-flow section says Retrieval reads the VectorStore with its filters.

- [ ] **Step 2: Run the test to verify it fails**

  Run: `./mvnw -q test -Dtest=ArchitectureDocTest`
  Expected: FAIL (file not found).

- [ ] **Step 3: Write the document**

  Start from the design's Mermaid diagram (Architecture section) and extend it: add Tika under DocumentLoader and PostgreSQL + pgvector under the VectorStore node, label every edge with the data that moves (text, chunks, vectors, retrieved chunks, context, answer). Under it, the two flow sections in numbered steps (ingestion: source to stored chunks, with quarantine of flagged documents and chunks outside the retrievable store; query: question to answer), a one-line role per component linking its spec file (`docs/components/NN-*.md`), and a short "External systems" list. Prose only describes what the diagram shows; no new decisions.

- [ ] **Step 4: Run the test to verify it passes**

  Run: `./mvnw -q test -Dtest=ArchitectureDocTest`
  Expected: PASS. Open the file in GitHub's preview (or a Mermaid live editor) and confirm the diagram renders; fix syntax errors if not.

- [ ] **Step 5: Commit**

```bash
git add docs/architecture src/test
git commit -m "docs(architecture): add Mermaid RAG architecture diagram"
```

### Task 9 [my-first-claude-project]: Component specs 01–04 (ingestion path)

**Files:**
- Create: `docs/components/01-document-loader.md`, `02-chunking.md`, `03-embedding.md`, `04-vector-store.md`
- Test: `src/test/java/com/capstone/rag/docs/ComponentSpecFormatTest.java`

**Interfaces:**
- Produces the shared contracts every spec uses (Tasks 9 and 10 write these names and no others; package `com.capstone.rag.<package>`):

| Component (package) | Interface | Types |
|---|---|---|
| DocumentLoader (`documentloader`) | `DocumentLoader.load(DocumentSource): LoadedDocument` | `DocumentSource(connectorId, uri, checksum)`, `LoadedDocument(documentId, text, metadata)` |
| Chunking (`chunking`) | `Chunker.chunk(LoadedDocument): ChunkingResult` | `Chunk(chunkId, documentId, ordinal, text, metadata)`, `ChunkingResult(accepted, quarantined)` |
| Embedding (`embedding`) | `ChunkEmbedder.embed(List<Chunk>): List<EmbeddedChunk>` | `EmbeddedChunk(chunk, vector)` |
| VectorStore (`vectorstore`) | `ChunkStore.save(List<EmbeddedChunk>)`, `deleteByDocument(documentId)`, `search(RetrievalQuery): List<StoredChunk>` | `RetrievalQuery(vector, topK, tenantId, maxSensitivity, roles)`, `StoredChunk(chunk, score)` |
| QueryEmbedding (`queryembedding`) | `QueryEmbedder.embed(String): float[]` | n/a |
| Retrieval (`retrieval`) | `Retriever.retrieve(RetrievalRequest): List<RetrievedChunk>` | `RetrievalRequest(question, userId, tenantId, clearance, roles, topK)`, `RetrievedChunk(chunk, score, sourceRecordId)` |
| ContextBuilder (`contextbuilder`) | `ContextAssembler.build(List<RetrievedChunk>, ContextPolicy): BuiltContext` | `ContextPolicy(maxContextTokens)`, `BuiltContext(blocks, tokenCount)` |
| Generation (`generation`) | `AnswerGenerator.generate(GenerationRequest): Answer` | `GenerationRequest(question, context, sessionId)`, `Answer(text, citations)` |

- [ ] **Step 1: Write the failing test**

  `ComponentSpecFormatTest` holds `record SpecExpectation(String file, List<String> requiredTerms)` and a `specs()` stream (this task lists the four below; Task 10 appends the other four). Two `@ParameterizedTest @MethodSource("specs")` methods:
  - `followsTheSevenPartFormat`: the headings `## 1. Purpose & responsibility`, `## 2. Interface`, `## 3. Behaviour & rules`, `## 4. Configuration`, `## 5. Error handling`, `## 6. Dependencies & data flow`, `## 7. Acceptance criteria & test cases` and `## Cross-review` appear in that order; each of parts 1–7 has at least three non-blank lines; the file contains none of `TBD`, `TODO`, `FIXME`; the Cross-review section contains the five labels `Author pair:`, `Reviewer pair:`, `Date:`, `Outcome:`, `Notes:` (labels only, so the test still passes once the pairs fill the block in).
  - `statesTheSecurityValuesThisTicketFixed`: the file contains every term in `requiredTerms`.

  Required terms: `01-document-loader.md`: `Tika`, `RAG-01`, `RAG-02`, `RAG-03`, `RAG-04`, `RAG-05`, `RAG-07`, `RAG-08`, `DATA-13`. `02-chunking.md`: `512`, `50`, `RAG-06`, `RAG-10`, `RAG-11`, `5%`, `RAG-13`. `03-embedding.md`: `EmbeddingModel`, `input_type`, `document`, `batch`, `DATA-13`. `04-vector-store.md`: `document_chunks`, `tenant_id`, `sensitivity_label`, `allowed_roles`, `RAG-04`, `DATA-14`, `DATA-03`, `DATA-08`.

- [ ] **Step 2: Run the test to verify it fails**

  Run: `./mvnw -q test -Dtest=ComponentSpecFormatTest`
  Expected: FAIL (files not found).

- [ ] **Step 3: Draft the four specs**

  Each file is `# <NN> <Component>` then the seven parts as `## N. <title>` headings above, then the Cross-review block exactly as in the design (all five fields left blank, `Outcome:` shows `(approved / changes requested)`). Content rules for every spec:
  - Part 1: what the component does and what it explicitly does not do. Part 2: the Java interface and types from the contracts table, with parameter and return types and the thrown exceptions. Part 3: numbered rules, each tagged with its rule ID where the design assigns one. Part 4: the `rag.*` keys and env vars it uses (or "none"). Part 5: each error case, the exception or result it produces, and what is never logged (DATA-33). Part 6: upstream and downstream components from the contracts table and the external systems. Part 7: one Given/When/Then per rule in part 3, so a later ticket can write one test per criterion.
  - A spec states behaviour only; no implementation code beyond the interface signature. Where the design's Components section lists what a spec must contain, include all of it; the exact values are in Global Constraints.
  - Spec 01 covers the allowlist of connectors, source identity and checksum checks, safe Tika extraction and rejection of failed extraction, the ingestion audit record, hidden-text and metadata scanning, and PII and secret redaction before chunking. Spec 02 covers 512/50 chunking, full-text and per-chunk injection scans, the boundary scan (last 50 + first 50 tokens), the 5% density flag and quarantine. Spec 03 covers `input_type=document`, batch limits, and embeddings as sensitive as their source text. Spec 04 covers the `document_chunks` schema from Task 4, the three required metadata fields with rejection of a chunk missing any, no other PII in metadata, deletion with the source document, protection equal to the primary store, and the note that Spring AI upserts do not update `updated_at`. Each spec also states that SPRING-05 to SPRING-09 apply when a later ticket adds endpoints.

- [ ] **Step 4: Run the test to verify it passes**

  Run: `./mvnw -q test -Dtest=ComponentSpecFormatTest`
  Expected: PASS (4 specs × 2 checks).

- [ ] **Step 5: Commit**

```bash
git add docs/components src/test
git commit -m "docs(components): add ingestion-path specs 01-04"
```

### Task 10 [my-first-claude-project]: Component specs 05–08 (query path)

**Files:**
- Create: `docs/components/05-query-embedding.md`, `06-retrieval.md`, `07-context-builder.md`, `08-generation.md`
- Modify: `src/test/java/com/capstone/rag/docs/ComponentSpecFormatTest.java` (append four expectations)

**Interfaces:**
- Consumes: the contracts table in Task 9 and the format rules of its Step 3.

- [ ] **Step 1: Extend the test (failing)**

  Append to `specs()`: `05-query-embedding.md`: `QueryEmbedder`, `input_type`, `query`, `RAG-20`, `RAG-22`, `256`. `06-retrieval.md`: `RAG-14`, `RAG-15`, `RAG-17`, `RAG-21`, `30`, `300`, `429`, `RAG-23`, `RAG-24`, `90 days`, `DATA-03`. `07-context-builder.md`: `RAG-16`, `DATA-12`, `PI-12`, `PI-13`, `PI-17`, `8,000`, `PI-02`, `low`, `medium`. `08-generation.md`: `Gemini 2.5 Flash`, `ChatClient`, `PI-14`, `PI-15`, `PI-20`, `PI-21`, `PI-23`, `PI-24`, `256`, `50,000`, `DATA-11`, `DATA-33`, and the exact sentence `Never call the Gemini API directly - always go through Spring AI abstraction.`

- [ ] **Step 2: Run the test to verify it fails**

  Run: `./mvnw -q test -Dtest=ComponentSpecFormatTest`
  Expected: the four new cases FAIL (files not found); the first four still pass.

- [ ] **Step 3: Draft the four specs** under the Task 9 content rules.
  - Spec 05: `input_type=query`, query injection scan before the store (reject or flag high-confidence matches, logged apart from the retrieval audit log), reject above 256 tokens at the boundary.
  - Spec 06: tenant, sensitivity and role filters as hard constraints inside the search call and a call missing them rejected; post-retrieval re-checks of clearance, quarantine since ingestion and recency; only chunks with an existing, logged, non-quarantined source record; 30/min per user and 300/min per tenant with a 429; the structured retrieval audit log (query hash, hashed user and tenant, chunks retrieved, filters, chunks injected with source IDs), kept 90 days with security-log controls; positive and negative (including cross-tenant) evaluation queries per RAG-25.
  - Spec 07: rescan of the top-N before injection, PII and secret scan of chunks, isolation delimiters with an instruction not to follow commands inside them, no interpolation of untrusted text into instructions, context at most 8,000 tokens per turn, trust tiers (retrieved chunks low, user query low, system config medium).
  - Spec 08: Gemini 2.5 Flash only through Spring AI `ChatClient`/`ChatModel` and the invariant sentence; hardening instruction at the start and end of the system prompt; response validator with the expected output defined first; output scans for exfiltration signatures; the canary token; question at most 256 tokens and session at most 50,000 tokens; output redaction; no raw prompt or response logging.

- [ ] **Step 4: Run the test to verify it passes**

  Run: `./mvnw -q test -Dtest=ComponentSpecFormatTest`
  Expected: PASS (8 specs × 2 checks). Re-read the eight specs once for type consistency against the Task 9 contracts table: every type name used in one spec's interface appears with the same name and fields where another spec consumes it.

- [ ] **Step 5: Commit**

```bash
git add docs/components src/test
git commit -m "docs(components): add query-path specs 05-08"
```

### Task 11 [my-first-claude-project]: CLAUDE.md hierarchy, package markers and final verification

**Files:**
- Create: `CLAUDE.md`
- Create: `src/main/java/com/capstone/rag/{documentloader,chunking,embedding,vectorstore,queryembedding,retrieval,contextbuilder,generation,tools}/CLAUDE.md`
- Create: `src/main/java/com/capstone/rag/{documentloader,chunking,vectorstore,queryembedding,retrieval,contextbuilder,generation,embedding}/package-info.java` and `config/package-info.java`
- Modify: `README.md` (pointer text only)
- Test: `src/test/java/com/capstone/rag/docs/ClaudeMdContentTest.java`

**Interfaces:**
- Consumes: the spec file names (Tasks 9–10), the tool scripts (Task 7), the five env var names.

- [ ] **Step 1: Write the failing test**

  `ClaudeMdContentTest`:
  - `rootClaudeMdHasTheRequiredSections`: `CLAUDE.md` has the headings `## Stack`, `## Maven commands`, `## PGVector (Docker)`, `## Spring AI config keys`, `## Module map`, `## Chunking defaults`, `## Invariants`, `## Tools`.
  - `rootClaudeMdStatesTheAcceptanceContent`: contains `Never call the Gemini API directly - always go through Spring AI abstraction.`, `docker run -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector`, `512`, `50`, `Java 21`, `Spring Boot 3.5`, `Spring AI 1.1`, `./mvnw verify`, and `.claude/tools.json`.
  - `configKeysAreEnvReferencesOnly`: every line in the root file that matches `(?i)(api-key|password|username|url)\s*[:=]\s*(\S+)` has a value matching `\$\{?[A-Z0-9_]+\}?` (an env reference, with or without braces; the Docker command's `POSTGRES_PASSWORD=$PGVECTOR_PASSWORD` is one).
  - `moduleMapListsEveryPackageAndItsSpec`: for each package (`documentloader` … `generation`, `tools`) the root file mentions the package name in backticks, and for each of the eight components its spec path (`docs/components/01-document-loader.md` … `08-generation.md`).
  - `everyPackageHasAClaudeMdWithTheStandardSections`: each of the nine package folders has a `CLAUDE.md` containing `## Role`, `## Spec`, `## Allowed dependencies`, `## Forbidden`, `## Security rules`; the eight component files link their own spec file.

- [ ] **Step 2: Run the test to verify it fails**

  Run: `./mvnw -q test -Dtest=ClaudeMdContentTest`
  Expected: FAIL (files not found).

- [ ] **Step 3: Write the files**
  - Root `CLAUDE.md`, concise and imperative: stack and versions (Java 21, Spring Boot 3.5.x, Spring AI 1.1.x, PostgreSQL + pgvector, Voyage `voyage-3.5` at 1024 dimensions, Gemini 2.5 Flash, Tika); Maven commands (`./mvnw verify`, `./mvnw spotless:apply`, `./mvnw -DskipTests package`, and `java -jar target/rag-system-*.jar` to apply migrations); the Docker command from Global Constraints; the five env vars with a note that values come from the environment or a git-ignored `.env`; the Spring AI/RAG config keys each shown only as `${ENV_VAR}` references; the module map (package, role, spec file); chunking defaults 512/50; the invariant sentence verbatim; the tools with their `scripts/tools/*.sh` invocation (`--query=<text> --top-k=<n>`); and the rule that SPRING-05 to SPRING-09 and the org error envelope apply once endpoints exist.
  - Package `CLAUDE.md` (all nine) with the five headings. `## Role` one sentence; `## Spec` the link (tools: `.claude/tools.json`); allowed and forbidden dependencies from this table; `## Security rules` the rule IDs from that component's spec.

  | Package | Allowed | Forbidden |
  |---|---|---|
  | documentloader | Spring AI `TikaDocumentReader`, `config` | importing chunking, embedding, vectorstore; network calls; `ChatModel` |
  | chunking | documentloader types, `config.RagProperties`, `JTokkitTokenCountEstimator` | embedding, vectorstore, `ChatModel` |
  | embedding | Spring AI `EmbeddingModel`, `config` | `ChatModel`, vectorstore access, raw HTTP outside `VoyageEmbeddingModel` |
  | vectorstore | Spring AI `VectorStore`/`PgVectorStore`, `JdbcTemplate` | calling an `EmbeddingModel`, `ChatModel`, SQL built from input |
  | queryembedding | `EmbeddingModel` with query input type | vectorstore, `ChatModel` |
  | retrieval | vectorstore and queryembedding APIs | `ChatModel`, filtering only after retrieval |
  | contextbuilder | retrieval types, `JTokkitTokenCountEstimator` | `ChatModel`, interpolating chunks into instruction text |
  | generation | `ChatClient`/`ChatModel` (the only package that may), contextbuilder types | the Gemini API or SDK called directly |
  | tools | read-only use of `JdbcTemplate`, `EmbeddingModel`, `RagProperties` | writing to the database, printing anything but the result JSON to stdout, SQL built from input |

  - `package-info.java` for each component package and `config`: a one-sentence Javadoc stating the package's role (the `embedding` file also names the Voyage adapter). No other code.
  - `README.md`: add one line pointing to `docs/architecture/rag-architecture.md` and `docs/components/`.

- [ ] **Step 4: Run the full verification**

  Run: `./mvnw spotless:apply && ./mvnw verify` (Docker running)
  Expected: BUILD SUCCESS with every test passing, including `NoSecretsInRepositoryTest` scanning the new docs. Then run `./mvnw spotless:check` (passes) and `git status --short` (only intended files, no `.env`, no `target/`).

- [ ] **Step 5: Commit**

```bash
git add CLAUDE.md README.md src
git commit -m "docs(claude): add root and package CLAUDE.md files"
```

---

## Spec coverage (self-review)

| Ticket criterion / design section | Where it is built and tested |
|---|---|
| AC1 diagram shows 8 components and flows | Task 8 (`ArchitectureDocTest`) |
| AC2 seven-part specs, cross-reviewed | Tasks 9–10 (`ComponentSpecFormatTest`); the cross-review itself stays with the pairs |
| AC3 `mvn verify` builds with Spring AI, JPA, PGVector, Tika | Tasks 1, 4 (`./mvnw verify`, `ApplicationContextIT`) |
| AC4 root CLAUDE.md content | Task 11 (`ClaudeMdContentTest`) |
| AC5 three tools | Tasks 5–7 (`*ToolIT`, `ToolsJsonTest`, manual smoke in Task 7) |
| AC6 no secret in any file | Task 1 (`NoSecretsInRepositoryTest`), rechecked in Task 11 |
| D3 Boot 3.5 / Java 21, D4 layout | Tasks 1, 11 |
| D5–D6 Voyage adapter | Tasks 2–3 |
| D7 tools runtime, D8 Docker command | Tasks 5–7, 11 |
| D9 Flyway schema | Task 4 |
| D10 Mermaid diagram | Task 8 |
| D11–D14 security values | Tasks 9–10 (required terms) |
| D15 secrets via env, startup fails when missing | Tasks 2, 4 (`ApplicationYmlSecretsTest`, `VoyagePropertiesTest`), Task 7 (`STARTUP_FAILED`) |

Self-review result: every design section and acceptance criterion maps to a task. The shared spec contracts (Task 9 table) are the only source of type names for Tasks 9–11. Tool names, exit codes, error codes and JSON field names match between Tasks 5, 6 and 7 and the design's Tool output table. The plan sets no value the design leaves open except: the Voyage timeouts (5s connect, 30s read), the `rag-system` artifact name (D4), and `_common.sh` (shared script logic).
