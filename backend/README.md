# Students backend

Spring Boot 4.2 on Java 25 with SQL Server. It serves `POST /api/students`.

## Prerequisites

- Java 25 (LTS)
- Docker, for the tests (they start a throw-away SQL Server with Testcontainers)
- A SQL Server instance, to run the app

## Configuration

The app reads six environment variables. A missing database variable stops startup. Nothing secret is committed.

| Variable | Meaning |
|---|---|
| `DB_URL` | JDBC URL, for example `jdbc:sqlserver://localhost:1433;databaseName=students;encrypt=true;trustServerCertificate=true`. `trustServerCertificate=true` switches off TLS certificate checks: use it for a local dev server only, and use `trustServerCertificate=false` with a trusted certificate in every shared environment |
| `DB_USERNAME` | Database user (read/write on the `students` table only, never an admin account) |
| `DB_PASSWORD` | Database password |
| `DB_MIGRATION_USERNAME` | Database user Flyway uses at startup to create and change tables (needs DDL rights; the app itself never uses it) |
| `DB_MIGRATION_PASSWORD` | Password of the migration user |
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated browser origins allowed to call the API (the `local` profile sets `http://localhost:4200`) |

For local work copy `.env.example` to `.env` and fill it in. The `local` profile reads `.env` from this folder. `.env` is git-ignored.

The database schema is created by Flyway when the app starts (`src/main/resources/db/migration`). A rollback script for each migration sits in `src/main/resources/db/rollback`. It is not run automatically.

## Run

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The API listens on port 8080.

## Test and format

```bash
./mvnw verify            # tests (Docker needed) and the format check
./mvnw spotless:apply    # fix formatting (google-java-format)
```

## The endpoint

`POST /api/students` with `Content-Type: application/json`. It is public: there is no login yet. Every response uses the envelope `{ "data": ..., "meta": { "requestId": ... } }`, and errors use `{ "error": { "code", "message", "details": [ { "field", "issue" } ] }, "meta": ... }`.

Swagger UI is at <http://localhost:8080/swagger-ui.html> and the OpenAPI document at `/v3/api-docs`. Both are on only with the `local` profile.
