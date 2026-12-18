# TKT-1 Add Student Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Lay the project foundation (Spring Boot backend on SQL Server, Angular frontend) and ship the first feature: add a student through a form backed by `POST /api/students`.

**Architecture:** One repo, two independent apps. `backend/` is a package-by-feature Spring Boot app (controller -> service -> Spring Data repository, one `@RestControllerAdvice`, Flyway-managed `students` table). `frontend/` is a zoneless standalone-component Angular app whose only backend caller is `src/app/core/api/`.

**Tech Stack:** Java 25 LTS, Spring Boot 4.2, Maven wrapper, Spring Data JPA, Flyway, SQL Server, springdoc, JUnit 5 + MockMvc + Testcontainers; Angular 22, TypeScript, Bootstrap 5, Vitest.

**Spec:** `docs/specs/TKT-1-add-student-design.md` (approved design; the ADR decisions it records are binding).

## Global Constraints

- Java 25 LTS and Spring Boot 4.2 (SPRING-01), built with the committed Maven wrapper `./mvnw`; the Java version is set in `pom.xml`. This overrides the ticket's "Java 11" (ADR decision).
- Node 24 LTS (24.15 or newer), Angular 22, TypeScript `~6.0`, `"strict": true` and `strictTemplates: true`, npm with a committed `package-lock.json`.
- Styling is Bootstrap 5 only. No Tailwind and no second styling approach. This overrides ANG-14 (ADR decision).
- Backend base package `com.example.students`; features are packaged by feature (`student/`), plus `config/`, `error/`, `web/`.
- `POST /api/students` is public (declared exception to API-01), has no rate limit (API-35 = none), and student ids are `BIGINT IDENTITY` (declared override of API-04). Student data is kept until deleted (DATA-03), with no deletion job.
- Every response uses the org envelope `{ "data", "meta": { "requestId" } }`; every error uses `{ "error": { "code", "message", "details": [ { "field", "issue" } ] }, "meta": { "requestId" } }`; every response carries `X-Request-Id`. Never a stack trace, SQL or class name in a response.
- No name, email, phone number or date of birth in any log line (DATA-33). Logs are structured JSON.
- Date-only fields are `YYYY-MM-DD` strings in the API and SQL `DATE`; `createdAt` is ISO 8601 with timezone.
- Schema changes only through Flyway migrations; `spring.jpa.hibernate.ddl-auto` is `validate`. No SQL built from user input.
- No secrets in the repo. Database settings come from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`; a missing one fails startup. Only `.env.example` (placeholders) is committed.
- Test data is fake only (`@example.com`, `555` numbers). Tests never call a real backend or a cloud database.
- Gates before a PR. Backend: `./mvnw verify` and `./mvnw spotless:check`. Frontend: `npm run lint`, `npm test`, `npm run build`, `npx prettier --check .`.
- New packages were checked on their registries (exist, stable release, MIT or Apache-2.0). Do not add any other direct dependency without a recorded reason (OSS-14).

**Convention overrides recorded in the ADR** (reviewers should not flag them): Java 25/Spring Boot 4.2 instead of the ticket's Java 11; Bootstrap instead of Tailwind (ANG-14); public endpoint (API-01); guessable numeric ids (API-04); no rate limit (API-35 = none); retention until deleted (DATA-03). The database convention's "use `TEXT` over `VARCHAR(n)`" is not followed: SQL Server cannot put a unique index on unbounded text, so `NVARCHAR(n)` with real limits is used (design decision 12). The "timestamps with timezone" rule applies to `created_at`/`updated_at` only (decision 17).

## Review Focus

Inputs the spec implies but its listed tests do not pin; each has a test in the owning task.

1. Email typed with padding or mixed case (`"  Test@Example.COM "`) must count as the same email as `test@example.com` (409), and be stored trimmed and lowercase (Task 4 service test, Task 5 integration test).
2. Whitespace-only text fields, and the length boundaries (name 100 vs 101 characters, email 254 vs 255) must give 400 on that field, never 500 (Task 4 controller test).
3. Impossible or wrongly formatted dates (`2026-02-30`, `17/05/2004`) and a date of birth equal to today must give 400 `VALIDATION_ERROR` on that field (Task 4 controller test).
4. Bodies that are not the expected object (empty body, `null`, `[]`, a number where a string is expected) must give 400, never 500 (Task 2 handler test, Task 4 controller test).
5. Pressing Enter or double-clicking Save while a save is pending sends one request, and a 400 detail for a field the form does not show lands in the general error area instead of being lost (Task 9 component test).

---

## Repo map

| Order | Repo | Tasks | What changes |
|---|---|---|---|
| 1 | my-first-claude-project | 1-9 | `backend/`: Spring Boot app, students table, `POST /api/students`, Swagger (Tasks 1-5). `frontend/`: Angular Add Student form (Tasks 6-9). Root README. |

## Repo 1: my-first-claude-project

All paths are relative to the repo root. Backend Java paths are under `backend/src/main/java/com/example/students/` and tests under `backend/src/test/java/com/example/students/` (written `main/` and `test/` below). Spring Boot 4 split its test and auto-configuration packages by module (for example the `@WebMvcTest` and `MockMvc` support lives in `spring-boot-starter-webmvc-test`): take import names from the compiler, not from memory.

### Task 1 [my-first-claude-project]: Backend skeleton, configuration and formatting

**Files:**
- Create: `backend/pom.xml`, `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties`
- Create: `backend/.gitignore`, `backend/.env.example`
- Create: `backend/src/main/resources/application.yml`, `backend/src/main/resources/application-local.yml`
- Create: `main/Application.java`, `main/config/AppProperties.java`, `main/config/ClockConfig.java`
- Create: `test/TestcontainersConfiguration.java`, `test/ApplicationContextTest.java`, `test/config/AppPropertiesTest.java`

**Interfaces:**
- Produces: `record AppProperties(@NotNull Cors cors)` with nested `record Cors(@NotNull List<String> allowedOrigins)`, bound from prefix `app`, `@Validated`, registered with `@ConfigurationPropertiesScan` on `Application`. `@Bean Clock clock()` returning `Clock.systemUTC()` in `ClockConfig`. Test helper `TestcontainersConfiguration` (a `@TestConfiguration(proxyBeanMethods = false)` with one `@Bean @ServiceConnection MSSQLServerContainer` using the image name held in a single constant, `.acceptLicense()`), imported by every Spring context test that needs a database.

- [ ] **Step 1: Generate the project** with `https://start.spring.io` (or `mvn wrapper:wrapper` plus a hand-written pom): Maven, Java 25, Spring Boot 4.2.1, group `com.example`, artifact `students`, in `backend/`. The parent is `spring-boot-starter-parent` 4.2.1. Direct dependencies, all versions from the Boot BOM except springdoc and Spotless: `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-data-jpa`, `spring-boot-starter-flyway`, `org.flywaydb:flyway-sqlserver`, `com.microsoft.sqlserver:mssql-jdbc` (runtime), `org.springdoc:springdoc-openapi-starter-webmvc-ui` 3.3.0 (version in a `<properties>` entry), and test scope `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-testcontainers`, `org.testcontainers:testcontainers-junit-jupiter`, `org.testcontainers:testcontainers-mssqlserver`. Add `com.diffplug.spotless:spotless-maven-plugin` 3.12.0 with the google-java-format step, bound to `check` (SPRING-13). Set `<java.version>25</java.version>`. Delete any `HELP.md` and generated sample test.
- [ ] **Step 2: Write the failing tests.**
  - `AppPropertiesTest` (uses `ApplicationContextRunner` with `@EnableConfigurationProperties(AppProperties.class)`, no Docker): `bindsAllowedOrigins` (`app.cors.allowed-origins=http://localhost:4200` gives a one-element list) and `emptyOriginsAreAllowed` (property absent or empty gives an empty list, no failure).
  - `ApplicationContextTest` (`@SpringBootTest` + `@Import(TestcontainersConfiguration.class)`): `contextLoads`.
  - Run: `cd backend && ./mvnw test`. Expected: FAIL (classes missing).
- [ ] **Step 3: Implement** `Application` (`@SpringBootApplication`, `@ConfigurationPropertiesScan`), `AppProperties`, `ClockConfig`, `TestcontainersConfiguration`. `application.yml` (non-secret defaults only): `spring.datasource.url|username|password` = `${DB_URL}` / `${DB_USERNAME}` / `${DB_PASSWORD}` with no defaults; `spring.jpa.hibernate.ddl-auto: validate`; `spring.jpa.open-in-view: false`; `spring.web.resources.add-mappings: false`; `spring.jackson.deserialization.fail-on-unknown-properties: true`; `server.error.include-stacktrace: never`; `server.server-header: ""`; `app.cors.allowed-origins: ${APP_CORS_ALLOWED_ORIGINS:}`; `springdoc.api-docs.enabled: false` and `springdoc.swagger-ui.enabled: false`; `logging.structured.format.console: logstash` (Boot's built-in structured logging, so no logging dependency; it includes MDC). `application-local.yml`: `spring.config.import: optional:file:.env[.properties]`, springdoc api-docs and swagger-ui enabled, `app.cors.allowed-origins: http://localhost:4200`. `.env.example` lists `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_CORS_ALLOWED_ORIGINS` with obvious placeholders.
- [ ] **Step 4: Update `backend/.gitignore`** to cover `target/`, `.env`, `.env.*` (but not `.env.example`), and IDE folders.
- [ ] **Step 5: Run `cd backend && ./mvnw verify` and `./mvnw spotless:check`** (apply `./mvnw spotless:apply` first if needed). Expected: PASS (needs Docker). Then confirm the fail-fast rule: with `DB_URL` unset, `./mvnw spring-boot:run` stops at startup naming `DB_URL` as unresolved.
- [ ] **Step 6: Commit**
```bash
git add backend
git commit -m "feat(backend): add Spring Boot skeleton with validated configuration"
```

### Task 2 [my-first-claude-project]: Request ID, security headers, CORS and the error envelope

**Files:**
- Create: `main/web/RequestIdFilter.java`, `main/web/SecurityHeadersFilter.java`, `main/web/ApiResponse.java`
- Create: `main/config/CorsConfig.java`
- Create: `main/error/AppError.java`, `ValidationError.java`, `ConflictError.java`, `FieldIssue.java`, `ErrorResponse.java`, `GlobalExceptionHandler.java`
- Test: `test/web/RequestIdFilterTest.java`, `test/web/SecurityHeadersFilterTest.java`, `test/config/CorsConfigTest.java`, `test/error/GlobalExceptionHandlerTest.java`, and a test-only controller `test/error/ProbeController.java`

**Interfaces:**
- Consumes: `AppProperties` (Task 1).
- Produces:
  - `RequestIdFilter extends OncePerRequestFilter` with `public static final String HEADER = "X-Request-Id"`, `MDC_KEY = "requestId"`, and `static String currentRequestId()` (reads MDC). It accepts an incoming header only if it is a well-formed UUID, otherwise generates one, and clears MDC afterwards.
  - `ApiResponse<T>(T data, Meta meta)` with nested `record Meta(String requestId)` and `static <T> ApiResponse<T> of(T data)` (uses `currentRequestId()`).
  - `FieldIssue(String field, String issue)`. `abstract class AppError extends RuntimeException` with `String code()` and `List<FieldIssue> details()`. `ValidationError(String message, List<FieldIssue> details)` (code `VALIDATION_ERROR`) and `ConflictError(String code, String message, List<FieldIssue> details)`.
  - `ErrorResponse(ErrorBody error, ApiResponse.Meta meta)` with nested `ErrorBody(String code, String message, List<FieldIssue> details)`.
  - `GlobalExceptionHandler`: the only `@RestControllerAdvice`, extends `ResponseEntityExceptionHandler`.
  - Filter order is request ID (highest precedence), then security headers, then CORS (`FilterRegistrationBean<CorsFilter>` built from the one `CorsConfigurationSource`).

- [ ] **Step 1: Write the failing tests.**
  - `RequestIdFilterTest` (plain `MockHttpServletRequest`/`MockFilterChain`): `generatesUuidWhenAbsent`, `reusesWellFormedIncomingId`, `replacesMalformedIncomingId` (e.g. `abc\r\nX-Evil: 1` is never echoed), `clearsMdcAfterRequest`; the response header equals the MDC value seen inside the chain.
  - `SecurityHeadersFilterTest`: `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store`, `X-Frame-Options: DENY` are present.
  - `CorsConfigTest` (`@WebMvcTest` importing `CorsConfig`, `ProbeController`, `AppProperties` with origin `http://localhost:4200`): a preflight `OPTIONS` from that origin for `POST` returns `Access-Control-Allow-Origin: http://localhost:4200`, allows only `POST`/`OPTIONS` and `Content-Type`, and has no `Access-Control-Allow-Credentials`; a preflight from `http://evil.example.com` gets no allow-origin header.
  - `GlobalExceptionHandlerTest` (`@WebMvcTest` with `ProbeController`, which has a `POST /probe` taking a `@Valid` record with `@NotBlank String name` and an `@NotNull LocalDate when`, plus `GET /probe/conflict`, `/probe/integrity` (throws `DataIntegrityViolationException` naming `uq_students_email`), `/probe/boom` (throws `IllegalStateException("secret internal detail")`)). Each asserts status, `error.code`, the `details`, the `meta.requestId` equal to the `X-Request-Id` header: validation failure gives 400 `VALIDATION_ERROR` with `details[0].field == "name"`; an unknown property gives 400 with that property as the field; an invalid date value gives 400 with `when` as the field; unreadable, empty, `null` and `[]` bodies give 400 with `details == []`; unknown route 404 `NOT_FOUND`; wrong method 405 `METHOD_NOT_ALLOWED`; non-JSON content type 415 `UNSUPPORTED_MEDIA_TYPE`; `ConflictError` 409 with its code; integrity violation on `uq_students_email` 409 `EMAIL_ALREADY_EXISTS` with the `email` detail; unexpected exception 500 `INTERNAL_ERROR` whose body contains neither `secret internal detail` nor `IllegalStateException` nor a stack trace.
  - Run: `cd backend && ./mvnw test -Dtest='RequestIdFilterTest,SecurityHeadersFilterTest,CorsConfigTest,GlobalExceptionHandlerTest'`. Expected: FAIL.
- [ ] **Step 2: Implement** the two filters, `ApiResponse`, `CorsConfig` (`CorsConfigurationSource` bean from `AppProperties`: origins from config, methods `POST` and `OPTIONS`, header `Content-Type`, `allowCredentials` false) and the error types.
- [ ] **Step 3: Implement `GlobalExceptionHandler`** by overriding the `ResponseEntityExceptionHandler` hooks for bean-validation failures, unreadable bodies, wrong method, unsupported media type, and unknown route (both `NoHandlerFoundException` and `NoResourceFoundException`), plus `@ExceptionHandler` methods for `AppError`, `DataIntegrityViolationException` (409 only when the root-cause message names `uq_students_email`, otherwise 500) and `Exception`. Field name rules: bean-validation errors use the failing property name; for an unreadable body use the Jackson exception's path (property name) when it identifies one, with the issue `Unknown field` or `Invalid value`, and `details == []` when no property is identified. Issue texts for annotations are set where the annotation is used (Task 4). Log 4xx at WARN with code and field names only, 5xx at ERROR with the exception and request ID, never the body. Always return the `ErrorResponse` envelope and `Content-Type: application/json`.
- [ ] **Step 4: Run the tests from Step 1.** Expected: PASS. If a scalar like `{"name": 123}` is silently accepted as a string, turn off Jackson's scalar coercion in `application.yml` and add that case to the handler test.
- [ ] **Step 5: Run `./mvnw spotless:apply verify`.** Expected: PASS.
- [ ] **Step 6: Commit**
```bash
git add backend
git commit -m "feat(backend): add request id, security headers, CORS and error envelope"
```

### Task 3 [my-first-claude-project]: students table, entity and repository

**Files:**
- Create: `backend/src/main/resources/db/migration/V1__create_students_table.sql`
- Create: `backend/src/main/resources/db/rollback/V1__create_students_table_down.sql`
- Create: `main/student/Student.java`, `main/student/Gender.java`, `main/student/Course.java`, `main/student/StudentRepository.java`
- Test: `test/student/StudentSchemaIntegrationTest.java`

**Interfaces:**
- Produces: `enum Gender { MALE, FEMALE, OTHER }`; `enum Course { COMPUTER_SCIENCE, INFORMATION_TECHNOLOGY, BUSINESS_ADMINISTRATION, MECHANICAL_ENGINEERING, ELECTRICAL_ENGINEERING }`; JPA entity `Student` (table `students`, enums stored as strings) with getters `getId(): Long`, `getFirstName()`, `getLastName()`, `getEmail()`, `getPhoneNumber()`, `getDateOfBirth(): LocalDate`, `getGender(): Gender`, `getCourse(): Course`, `getEnrollmentDate(): LocalDate`, `getCreatedAt(): OffsetDateTime`, a protected no-arg constructor for JPA and one public all-fields-except-id/timestamps constructor; `createdAt` and `updatedAt` are set in `@PrePersist` and `updatedAt` also in `@PreUpdate` (UTC). `interface StudentRepository extends JpaRepository<Student, Long> { boolean existsByEmail(String email); }`.

- [ ] **Step 1: Write the failing test** `StudentSchemaIntegrationTest` (`@SpringBootTest` + `@Import(TestcontainersConfiguration.class)`, Flyway applied, `JdbcTemplate` and `StudentRepository` injected):
  - `idIsPrimaryKeyAndEmailIsUnique`: query `INFORMATION_SCHEMA.TABLE_CONSTRAINTS` for `students`: `pk_students` is `PRIMARY KEY`, `uq_students_email` is `UNIQUE` (AC6).
  - `savesAndReloadsEveryField`: save a `Student` with fake values, reload it, and assert every field, a non-null generated id and `createdAt`/`updatedAt` (this also proves `ddl-auto: validate` accepts the mapping).
  - `rejectsDuplicateEmailAtDatabaseLevel`: a second save with the same email throws `DataIntegrityViolationException`.
  - `rejectsCourseOutsideTheList`: a native `INSERT` with `course = 'PHYSICS'` fails on `ck_students_course`; the same for `gender = 'X'` and `ck_students_gender`.
  - `StudentRollbackIntegrationTest.rollbackScriptDropsTheTable` (its own class and context, so no test depends on execution order): run `db/rollback/V1__create_students_table_down.sql` with Spring's `ResourceDatabasePopulator` and assert the `students` table no longer exists.
  - Run: `cd backend && ./mvnw test -Dtest='StudentSchemaIntegrationTest,StudentRollbackIntegrationTest'`. Expected: FAIL.
- [ ] **Step 2: Write `V1__create_students_table.sql`** exactly as the design's `students` table: `id BIGINT IDENTITY(1,1)` with `CONSTRAINT pk_students PRIMARY KEY`; `first_name`/`last_name NVARCHAR(100)`, `email NVARCHAR(254)` with `CONSTRAINT uq_students_email UNIQUE`, `phone_number NVARCHAR(20)`, `date_of_birth DATE`, `gender NVARCHAR(10)` with `ck_students_gender`, `course NVARCHAR(50)` with `ck_students_course` (the five codes), `enrollment_date DATE`, `created_at` and `updated_at` `DATETIMEOFFSET` with default `SYSDATETIMEOFFSET()`; all `NOT NULL`. The rollback script is `DROP TABLE students;` only.
- [ ] **Step 3: Implement** the enums, `Student` and `StudentRepository`. If `ddl-auto: validate` reports a type mismatch on the `DATETIMEOFFSET` columns, add `@JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)` to the two `OffsetDateTime` fields.
- [ ] **Step 4: Run the tests from Step 1.** Expected: PASS.
- [ ] **Step 5: Run `./mvnw spotless:apply verify`.** Expected: PASS.
- [ ] **Step 6: Commit**
```bash
git add backend
git commit -m "feat(backend): add students table migration, entity and repository"
```

### Task 4 [my-first-claude-project]: Create-student service, DTOs and controller

**Files:**
- Create: `main/student/StudentDto.java`, `main/student/StudentService.java`, `main/student/StudentController.java`
- Test: `test/student/StudentServiceTest.java`, `test/student/StudentControllerTest.java`

**Interfaces:**
- Consumes: `Student`, `Gender`, `Course`, `StudentRepository` (Task 3); `ValidationError`, `ConflictError`, `FieldIssue`, `ApiResponse` (Task 2); `Clock` bean (Task 1).
- Produces:
  - `public final class StudentDto` (private constructor) holding `public record CreateStudentRequest(String firstName, String lastName, String email, String phoneNumber, LocalDate dateOfBirth, Gender gender, Course course, LocalDate enrollmentDate)` and `public record StudentResponse(Long id, String firstName, String lastName, String email, String phoneNumber, LocalDate dateOfBirth, Gender gender, Course course, LocalDate enrollmentDate, OffsetDateTime createdAt)` with `static StudentResponse from(Student)`.
  - `StudentService(StudentRepository, Clock)` with `@Transactional StudentResponse create(CreateStudentRequest request)`.
  - `StudentController`: `@RequestMapping("/api/students")`, `@PostMapping(consumes = "application/json") ResponseEntity<ApiResponse<StudentResponse>> create(@Valid @RequestBody CreateStudentRequest request)` returning 201.

Validation messages (the `issue` text the frontend shows; use exactly these): required fields `"<Label> is required"` (labels: First name, Last name, Email, Phone number, Date of birth, Gender, Course, Enrollment date); names `"<Label> must be 1 to 100 characters"`; email `"Enter a valid email address"` (and `"Email must be at most 254 characters"`); phone `"Enter a valid phone number (7 to 20 digits, spaces, brackets or dashes, optional + at the start)"`; date of birth in the past `"Date of birth must be before today"`; duplicate `"A student with this email already exists"`.

- [ ] **Step 1: Write the failing service tests** `StudentServiceTest` (JUnit 5 + Mockito, `Clock.fixed(2026-12-18T10:00:00Z, UTC)`):
  - `savesValidStudentAndReturnsId` (repository mock assigns id 12; response carries it) (AC1).
  - `storesEmailTrimmedAndLowercase` (input `"  Test@Example.COM "`, the saved entity email is `test@example.com`) and `duplicateCheckUsesNormalisedEmail` (`existsByEmail("test@example.com")` is what is asked).
  - `duplicateEmailThrowsConflictAndSavesNothing` (`ConflictError`, code `EMAIL_ALREADY_EXISTS`, detail field `email`; `save` never called) (AC3).
  - `dateOfBirthTodayOrFutureThrowsValidationError` (today `2026-12-18` and `2026-12-19` both fail with field `dateOfBirth`; `2026-12-17` passes) (AC4).
  - `futureEnrollmentDateIsAccepted`.
- [ ] **Step 2: Write the failing controller tests** `StudentControllerTest` (`@WebMvcTest(StudentController.class)` importing `GlobalExceptionHandler`, the filters and `AppProperties`; `StudentService` is `@MockitoBean`):
  - `createReturns201WithEnvelopeAndRequestId`: `data.id`, `data.email`, `meta.requestId` equals the `X-Request-Id` header, `data` has exactly the ten response fields and nothing else (AC1, API-26).
  - `eachMissingRequiredFieldReturns400WithThatField`: a parameterised test over the eight fields; `error.code == VALIDATION_ERROR`, `details[].field` contains it (AC2).
  - `whitespaceOnlyNamesAreRejected`; `nameLengthBoundary` (100 accepted, 101 rejected for both names); `emailLengthBoundary` (254 accepted, 255 rejected); `paddedEmailIsTrimmedBeforeValidation` (`"  a@example.com "` reaches the service as `a@example.com`).
  - `malformedEmailReturns400` (AC4); `phoneFormatRules` (`"+1 555 0100"` accepted; `"abc"`, 6 characters and 21 characters rejected).
  - `invalidDatesReturn400OnThatField`: `2026-02-30`, `17/05/2004`, `""` for both date fields.
  - `invalidEnumsReturn400`: `gender: "X"`, `course: "PHYSICS"`.
  - `unknownPropertyReturns400`; `emptyNullAndArrayBodiesReturn400` (no content, `null`, `[]`); `nonJsonContentTypeReturns415`; `getReturns405`.
  - `conflictFromServiceReturns409WithEmailDetail` (service mock throws `ConflictError`; `details[0].field == "email"`) (AC3).
  - Run: `cd backend && ./mvnw test -Dtest='StudentServiceTest,StudentControllerTest'`. Expected: FAIL.
- [ ] **Step 3: Implement `StudentDto`.** Request fields carry Bean Validation (`@NotBlank`, `@Size`, `@Email`, `@Pattern("^\\+?[0-9 ()-]{7,20}$")`, `@NotNull` on dates and enums) with the messages above. A compact constructor on `CreateStudentRequest` strips `firstName`, `lastName`, `email` and `phoneNumber` (null-safe) so validation and storage see trimmed values. Responses expose only the ten listed fields.
- [ ] **Step 4: Implement `StudentService.create`:** lowercase the (already trimmed) email, reject a date of birth that is not before `LocalDate.now(clock)` with `ValidationError` on `dateOfBirth`, reject an existing email with `ConflictError`, `saveAndFlush`, then log with `log.atInfo().addKeyValue("studentId", id).log("Student created")` and nothing else about the student. Implement `StudentController` (thin: delegate, wrap with `ApiResponse.of`, 201).
- [ ] **Step 5: Run the tests from Steps 1 and 2.** Expected: PASS.
- [ ] **Step 6: Run `./mvnw spotless:apply verify`, then commit**
```bash
git add backend
git commit -m "feat(backend): add create-student service, DTOs and controller"
```

### Task 5 [my-first-claude-project]: End-to-end database tests, Swagger and the backend README

**Files:**
- Create: `main/config/OpenApiConfig.java` (API title and description only; no security scheme because the endpoint is public)
- Modify: `main/student/StudentController.java` (add `@Operation`/`@ApiResponse` documentation for 201, 400, 409, 415, 500)
- Create: `backend/README.md`
- Test: `test/student/StudentCreateIntegrationTest.java`, `test/config/OpenApiDocsTest.java`, `test/student/NoPersonalDataInLogsTest.java`

**Interfaces:**
- Consumes: everything from Tasks 1-4.
- Produces: documented `POST /api/students` at `/v3/api-docs` and `/swagger-ui.html` under the `local` profile only.

- [ ] **Step 1: Write the failing tests** (`@SpringBootTest(webEnvironment = RANDOM_PORT)` or `MockMvc` auto-configured, `@Import(TestcontainersConfiguration.class)`, fake data only):
  - `StudentCreateIntegrationTest`: `postCreatesRowWithGeneratedId` (201, `data.id` positive, the row exists) (AC1); `sameEmailInDifferentCaseReturns409` (second POST with `TEST@Example.com` gives 409 `EMAIL_ALREADY_EXISTS` and one row remains) (AC3); `paddedMixedCaseEmailIsStoredNormalised` (stored value has no spaces and is lowercase); `concurrentDuplicatePostsGiveOneCreatedAndOneConflict` (two parallel requests with the same email: statuses are exactly one 201 and one 409, never 500).
  - `OpenApiDocsTest` (`@ActiveProfiles("local")`): `/v3/api-docs` lists `POST /api/students` with 201, 400 and 409 responses, and `/swagger-ui/index.html` (or `/swagger-ui.html` redirecting to it) is reachable (AC5). A second test, `docsAreOffWithoutLocalProfile` (default profile): `/v3/api-docs` and `/swagger-ui/index.html` give 404 (SPRING-08).
  - `NoPersonalDataInLogsTest` (`@ExtendWith(OutputCaptureExtension.class)`): after a successful create, a failed validation, and a 409, the captured output contains neither the submitted email, phone number, first name nor last name, and contains the `Student created` message with the id.
  - Run: `cd backend && ./mvnw test -Dtest='StudentCreateIntegrationTest,OpenApiDocsTest,NoPersonalDataInLogsTest'`. Expected: FAIL (docs and annotations missing; the others may already pass: keep them as regression tests).
- [ ] **Step 2: Implement** `OpenApiConfig` and the controller documentation annotations. Make sure no SQL or request-body logging is switched on (`spring.jpa.show-sql` stays false, no `logging.level` raised for Hibernate SQL or bind parameters).
- [ ] **Step 3: Write `backend/README.md`:** prerequisites (Java 25, Docker for tests, a SQL Server instance for running), the four environment variables and `.env`/`local` profile use, run (`./mvnw spring-boot:run -Dspring-boot.run.profiles=local`), test (`./mvnw verify`), format (`./mvnw spotless:apply`), the endpoint and where Swagger UI is (local profile only).
- [ ] **Step 4: Run the tests from Step 1, then `./mvnw spotless:apply verify`.** Expected: PASS.
- [ ] **Step 5: Commit**
```bash
git add backend
git commit -m "feat(backend): document POST /api/students and add end-to-end tests"
```

### Task 6 [my-first-claude-project]: Angular app scaffold with Bootstrap, lint and formatting

**Files:**
- Create (CLI-generated, then adjusted): `frontend/` with `angular.json`, `package.json`, `package-lock.json`, `tsconfig*.json`, `eslint.config.js`, `.prettierrc`, `.prettierignore`, `.gitignore`, `src/main.ts`, `src/index.html`, `src/styles.css`, `src/app/app.ts`, `app.html`, `app.css`, `app.spec.ts`, `app.config.ts`, `app.routes.ts`, `public/`
- Create: `frontend/src/environments/environment.ts`, `frontend/src/environments/environment.development.ts`
- Modify: `frontend/angular.json` (Bootstrap stylesheet, development file replacement)

**Interfaces:**
- Produces: `export const environment: { apiBaseUrl: string }` in both environment files (development value `http://localhost:8080`; production value `''`, meaning same origin).

- [ ] **Step 1: Generate the app** in `frontend/` with the Angular 22 CLI: CSS styles, routing on, SSR off, zoneless on, Vitest as the test runner, no git init (confirm the exact flag names with `npx @angular/cli@22 new --help`). Remove nothing the CLI generates for tests. Run `ng generate environments`.
- [ ] **Step 2: Set the compiler and runtime rules (ANG-01, ANG-02).** In `tsconfig.json` set `"strict": true` and `angularCompilerOptions.strictTemplates: true`; confirm `zone.js` is not in `package.json`; confirm `app.ts` uses `ChangeDetectionStrategy.OnPush`. Keep `.prettierrc` as generated (ANG-12) and make `.prettierignore` cover `dist/`, `.angular/` and lock files.
- [ ] **Step 3: Add the linters and Bootstrap.** `npx ng add angular-eslint` and add `"lint": "ng lint"` to `package.json` scripts (ANG-11); keep the template accessibility rules enabled in `eslint.config.js` (ANG-09); add `prettier` as a dev dependency if the CLI did not (`npx prettier --check .` must run). Add `bootstrap` 5.3 as a dependency and list `node_modules/bootstrap/dist/css/bootstrap.min.css` first in the `styles` array of `angular.json`; no Bootstrap JavaScript. `src/styles.css` stays empty of Tailwind (no `@import "tailwindcss"`).
- [ ] **Step 4: Replace the generated placeholder page.** `app.html` holds only `<router-outlet />` inside a Bootstrap `container`; update `app.spec.ts` so it asserts the app component renders a `router-outlet`. Add `.env`, `.env.*` and `/coverage` to `frontend/.gitignore` if missing (ANG-15: nothing secret in `src/environments/`).
- [ ] **Step 5: Run `cd frontend && npm run lint && npm test && npm run build && npx prettier --check .`.** Run `npx prettier --write .` first if needed. Expected: PASS.
- [ ] **Step 6: Commit**
```bash
git add frontend
git commit -m "feat(frontend): scaffold Angular 22 app with Bootstrap, lint and Vitest"
```

### Task 7 [my-first-claude-project]: Typed API client, interceptor and `ApiError`

**Files:**
- Create: `frontend/src/app/core/api/api-error.ts`, `api-base-url.ts`, `student-models.ts`, `api-client.ts`, `api.interceptor.ts`
- Modify: `frontend/src/app/app.config.ts`
- Test: `frontend/src/app/core/api/api-error.spec.ts`, `api.interceptor.spec.ts`, `api-client.spec.ts`

**Interfaces:**
- Produces:
  - `student-models.ts`: `type Gender = 'MALE' | 'FEMALE' | 'OTHER'`; `type Course = 'COMPUTER_SCIENCE' | 'INFORMATION_TECHNOLOGY' | 'BUSINESS_ADMINISTRATION' | 'MECHANICAL_ENGINEERING' | 'ELECTRICAL_ENGINEERING'`; `interface CreateStudentRequest { firstName: string; lastName: string; email: string; phoneNumber: string; dateOfBirth: string; gender: Gender; course: Course; enrollmentDate: string }`; `interface StudentResponse` (those fields plus `id: number` and `createdAt: string`).
  - `api-error.ts`: `interface ApiErrorDetail { field: string; issue: string }`; `class ApiError extends Error { constructor(readonly status: number, readonly code: string | null, readonly details: ApiErrorDetail[]) }`; `const GENERIC_ERROR_MESSAGE = 'Something went wrong. Please try again.'` used as the error `message`. `status` is `0` with code `TIMEOUT` or `NETWORK` for a timeout or a failure with no response.
  - `api-base-url.ts`: `const API_BASE_URL = new InjectionToken<string>('API_BASE_URL')`.
  - `api.interceptor.ts`: `const REQUEST_TIMEOUT_MS = 10_000`; `const apiInterceptor: HttpInterceptorFn` (RxJS `timeout`, then maps every failure to `ApiError`; for an error body shaped `{ error: { code, details } }` it keeps `code` and `details`, otherwise `null` and `[]`).
  - `api-client.ts`: `@Injectable({ providedIn: 'root' }) class ApiClient { createStudent(request: CreateStudentRequest): Observable<StudentResponse> }` posting to `${baseUrl}/api/students`, getting `HttpClient` and the base URL through `inject()` (ANG-08) and unwrapping `data` from the envelope.
  - `app.config.ts`: `provideHttpClient(withInterceptors([apiInterceptor]))` and `{ provide: API_BASE_URL, useValue: environment.apiBaseUrl }`.

- [ ] **Step 1: Write the failing tests** (`HttpTestingController`, Vitest fake timers for the timeout):
  - `api-client.spec.ts`: `createStudent` sends `POST <base>/api/students` with the JSON body and emits the unwrapped `StudentResponse` for a 201 envelope.
  - `api.interceptor.spec.ts`: a 400 error body keeps `status 400`, `code VALIDATION_ERROR` and its `details`; a 409 keeps `EMAIL_ALREADY_EXISTS`; a 500 with an HTML or empty body becomes `ApiError` with `code null`, `details []` and the generic message (never the raw server text); a status-0 network error becomes `NETWORK`; no response within 10 seconds becomes `TIMEOUT`.
  - `api-error.spec.ts`: constructing an `ApiError` exposes `status`, `code`, `details` and the generic message.
  - Run: `cd frontend && npm test`. Expected: FAIL.
- [ ] **Step 2: Implement** the files above. The interceptor is the only place that maps `HttpErrorResponse` to `ApiError` (ANG-06); no component or other file imports `HttpClient`.
- [ ] **Step 3: Run `npm run lint && npm test && npm run build && npx prettier --check .`.** Expected: PASS.
- [ ] **Step 4: Commit**
```bash
git add frontend
git commit -m "feat(frontend): add typed API client, interceptor and ApiError"
```

### Task 8 [my-first-claude-project]: Form validators and option lists

**Files:**
- Create: `frontend/src/app/add-student/student-validators.ts`, `frontend/src/app/add-student/student-options.ts`
- Test: `frontend/src/app/add-student/student-validators.spec.ts`

**Interfaces:**
- Consumes: `Gender`, `Course` (Task 7).
- Produces:
  - `student-validators.ts`: `const PHONE_PATTERN = /^\+?[0-9 ()-]{7,20}$/`; `function isBeforeToday(isoDate: string, now: Date): boolean` (plain function, no Angular, compares calendar dates); `function pastDate(): ValidatorFn` (error key `pastDate`, uses `isBeforeToday` with `new Date()`; empty value is valid, `required` handles it); `function phoneNumber(): ValidatorFn` (error key `phoneNumber`, empty value valid).
  - `student-options.ts`: `interface Option<T extends string> { code: T; label: string }`; `const GENDER_OPTIONS: readonly Option<Gender>[]` (Male, Female, Other) and `const COURSE_OPTIONS: readonly Option<Course>[]` (Computer Science, Information Technology, Business Administration, Mechanical Engineering, Electrical Engineering), in that order, codes matching the API enums.

- [ ] **Step 1: Write the failing tests** `student-validators.spec.ts` (fake system time `2026-12-18`):
  - `isBeforeToday`: `'2026-12-17'` true; `'2026-12-18'` false; `'2026-12-19'` false; `'not-a-date'` false.
  - `pastDate()`: today and a future date give `{ pastDate: true }`; a past date and an empty value give `null`.
  - `phoneNumber()`: accepts `+1 555 0100`, `(555) 010-0100`, `5550100`; rejects `abc`, `123456` (6 characters), a 21-character number, `++15550100`; empty value gives `null`.
  - Run: `cd frontend && npm test`. Expected: FAIL.
- [ ] **Step 2: Implement** the two files. `student-options.ts` holds no logic.
- [ ] **Step 3: Run `npm run lint && npm test && npx prettier --check .`.** Expected: PASS.
- [ ] **Step 4: Commit**
```bash
git add frontend
git commit -m "feat(frontend): add student form validators and option lists"
```

### Task 9 [my-first-claude-project]: Add Student page, route and documentation

**Files:**
- Create: `frontend/src/app/add-student/add-student.ts`, `add-student.html`, `add-student.spec.ts`
- Modify: `frontend/src/app/app.routes.ts`, `frontend/README.md`, `README.md`

**Interfaces:**
- Consumes: `ApiClient`, `ApiError`, `CreateStudentRequest`, `StudentResponse` (Task 7); `pastDate`, `phoneNumber`, `GENDER_OPTIONS`, `COURSE_OPTIONS` (Task 8).
- Produces: standalone OnPush component `AddStudent` (selector `app-add-student`) mounted at the root route `''`; signals `isSaving`, `successMessage`, `generalError`; a typed Reactive Form whose control names equal the API property names (`firstName`, `lastName`, `email`, `phoneNumber`, `dateOfBirth`, `gender`, `course`, `enrollmentDate`); method `onSubmit(): void`.

User-visible texts (use exactly): required `"<Label> is required"` (same labels as Task 4); names/length `"<Label> must be 1 to 100 characters"`; email `"Enter a valid email address"`; phone `"Enter a valid phone number (7 to 20 digits, spaces, brackets or dashes, optional + at the start)"`; date of birth `"Date of birth must be before today"`; duplicate `"A student with this email already exists"`; success `"Student <First> <Last> was added (ID <id>)."`; generic `"Something went wrong. Please try again."`.

- [ ] **Step 1: Write the failing tests** `add-student.spec.ts` (`TestBed`, `ApiClient` replaced with a stub through a provider; fake data only; the real backend is never called):
  - `submittingEmptyShowsRequiredErrorOnEveryFieldAndCallsNoApi` (AC2).
  - `malformedEmailAndFutureDateOfBirthShowTheirMessages`; `todayAsDateOfBirthIsRejected` (AC4).
  - `validSubmitCallsCreateStudentWithTheExpectedPayload`: the payload has trimmed strings and the exact field names; the success message shows the returned ID; the form is cleared (AC1).
  - `saveIsDisabledWhileSavingAndOnlyOneRequestIsSent`: submitting twice (button click and form `submit` event, i.e. Enter) before the response sends one request.
  - `badRequestDetailsLandOnTheMatchingFields`; `badRequestDetailForAnUnknownFieldGoesToTheGeneralError` (a `details` entry for a field with no control, e.g. `"nickname"`, appears in the general error area) (AC2).
  - `duplicateEmailShowsTheMessageUnderEmail` (409 `EMAIL_ALREADY_EXISTS`) (AC3).
  - `serverErrorAndTimeoutShowTheGenericMessageAndKeepTheValues` (500 and `TIMEOUT` `ApiError`s).
  - `serverFieldErrorClearsWhenTheUserEditsTheField`.
  - `labelsAndLiveRegion`: every control is reachable by its label text (`getByLabelText`-style query on `<label for>`), and success/general-error messages sit inside an element with `aria-live`.
  - Run: `cd frontend && npm test`. Expected: FAIL.
- [ ] **Step 2: Implement `AddStudent`** with `inject(ApiClient)` (ANG-08), `FormBuilder` non-nullable controls with validators: `required` on all, `maxLength(100)` on names, `Validators.email` plus `maxLength(254)` on email, `phoneNumber()`, `pastDate()` on date of birth. On submit: mark all controls touched, stop if invalid or already saving; otherwise set `isSaving`, call `createStudent` with trimmed values, and on success set `successMessage`, reset the form and `isSaving`. On `ApiError`: status 409 with code `EMAIL_ALREADY_EXISTS` or a 400 sets a server error on the control named by each `details[].field` (issue text as the message) and sends details with no matching control to `generalError`; any other failure sets `generalError` to the generic message. The template uses Bootstrap form classes (`form-control`, `form-select`, `invalid-feedback`, `btn btn-primary`), `<label for>` on every input, `type="date"` for both dates, `<select>` for gender and course from the option lists, a disabled Save button while `isSaving()`, and renders user data with interpolation only (ANG-10).
- [ ] **Step 3: Route and documentation.** `app.routes.ts`: path `''` renders `AddStudent`. `frontend/README.md`: prerequisites (Node 24.15+), `npm install`, `npm start`, `npm test`, `npm run lint`, `npm run build`, how the backend URL is set in `src/environments/`. Root `README.md`: what the project is, prerequisites (Java 25, Node 24, Docker for backend tests, SQL Server), how to start the backend (local profile) and the frontend together, where Swagger UI is, links to both app READMEs.
- [ ] **Step 4: Run the full frontend gate, then the full backend gate:** `cd frontend && npm run lint && npm test && npm run build && npx prettier --check .`, then `cd backend && ./mvnw verify && ./mvnw spotless:check`. Expected: PASS.
- [ ] **Step 5: Commit**
```bash
git add frontend README.md
git commit -m "feat(frontend): add Add Student page, route and project documentation"
```

---

## Self-Review

- **Spec coverage:** AC1 -> Tasks 4, 5, 9. AC2 -> Tasks 2, 4, 9. AC3 -> Tasks 4, 5, 9. AC4 -> Tasks 4, 9. AC5 -> Task 5. AC6 -> Task 3. Design decisions 1-17 -> Tasks 1 (stack, config, Flyway/Boot setup), 3 (table, types, migration, rollback), 4 (course, enrollment, email), 5 (Swagger local-only), 6 and 9 (Bootstrap), 2 (CORS, headers, envelope). Logging without personal data -> Tasks 4 and 5. README/documentation (Definition of Done) -> Tasks 5 and 9.
- **Placeholder scan:** none; every message, status code, file path and command is named.
- **Type consistency:** `CreateStudentRequest`/`StudentResponse` field names are identical in Task 4 (Java) and Task 7 (TypeScript); `Gender`/`Course` codes match the Java enums; `ApiResponse.of`, `FieldIssue`, `ConflictError` signatures are defined in Task 2 and used unchanged in Tasks 4 and 5.
- **Proportion:** steps give signatures, test names with their assertions and the spec's exact values; method bodies are left to the implementer except where the design pins behaviour.
