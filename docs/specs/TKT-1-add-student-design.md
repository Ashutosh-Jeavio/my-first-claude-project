# TKT-1 — Add Student: design

## Summary for product

**What the customer can do**
- Open an "Add Student" page and save a new student by filling in First Name, Last Name, Email, Phone Number, Date of Birth, Gender, Course and Enrollment Date.
- Get a student ID automatically when the student is saved. Nobody types the ID.

**What they'll see**
- A single form with a Save button. Date of Birth and Enrollment Date use date pickers. Gender is a choice of Male, Female or Other. Course is a dropdown.
- A message under each field that is missing or wrong, both when the form catches it and when the server does.
- When the email is already used by another student: "A student with this email already exists", shown under Email.
- On success: a green message "Student <First> <Last> was added (ID 12)." and an empty form, ready for the next student.
- While saving, the Save button is disabled. If something goes wrong on the server side: "Something went wrong. Please try again.", and everything typed stays in the form.
- Labels and messages work with screen readers and the keyboard.

**Rules and limits**
- Every field is required.
- First and last name: 1 to 100 characters.
- Email must look like a real email address. Upper and lower case count as the same email, and two students can never share one.
- Phone number: 7 to 20 characters, using digits, spaces, brackets and dashes, with an optional "+" at the start.
- Date of birth must be before today. Enrollment date can be any real date, past or future.
- Course is one of: Computer Science, Information Technology, Business Administration, Mechanical Engineering, Electrical Engineering.
- Student IDs are plain numbers that go up by one (1, 2, 3, ...).

**Not included**
- Seeing a list of students, viewing, editing, deleting or searching them.
- Logging in, roles or permissions. Anyone who can open the app can add a student.
- Payments and reports.

**Decisions that affect the product**
- There is no login yet, so anyone who can reach the app can add students until a later ticket adds sign-in.
- Course is picked from a fixed list of five courses rather than typed freely.
- Students can be enrolled with a future start date, for example someone joining next term.
- Student IDs are simple running numbers, which makes them easy to read but easy to guess.
- Student records are kept until they are deleted. There is no automatic clean-up, and deleting comes in a later ticket.
- The page uses the standard ready-made look the ticket asked for, rather than the company's usual styling kit.

## Context

The repository `my-first-claude-project` holds only a README. This ticket lays the project's foundation: a Spring Boot backend with a SQL Server database and a documented REST endpoint, plus an Angular frontend. The first feature is adding a student. The ticket asks for a small, beginner-friendly build with no extra architectural layers.

The student record holds personal data (name, email, phone, date of birth). The org security conventions therefore apply: server-side validation of every input, and no personal data in logs. Several ticket constraints conflict with org conventions. Each conflict was decided with the developer and is listed under Decisions and in the ADR.

## Repos

| Order | Repo | What changes | Stack |
|---|---|---|---|
| 1 | my-first-claude-project | New Spring Boot backend (`backend/`): students table, `POST /api/students`, Swagger. New Angular frontend (`frontend/`): Add Student form. This design and the plan are kept here too. | backend → Spring Boot<br>frontend → Angular |

## Decisions made during design

| # | Decision | Chosen | Why / note |
|---|---|---|---|
| 1 | Repo layout | Two apps: `backend/` and `frontend/`, each with its own build | Developer's choice. Keeps each stack's tooling separate. |
| 2 | Backend stack | Java 25 LTS + Spring Boot 4.2, Maven wrapper (org stack `backend/java/springboot`) | **Overrides the ticket's "Java 11" constraint.** Java 11 limits the app to Spring Boot 2.7, which no longer gets free security fixes. Approved by the developer. |
| 3 | Frontend stack | Angular 22 + TypeScript (org stack `frontend/angular`) | From the ticket. |
| 4 | Styling | Bootstrap 5 | **Overrides ANG-14 (Tailwind CSS 4) for this repo**, as the ticket asked. Bootstrap is the only styling approach in the repo. Approved by the developer. |
| 5 | Authentication | None. `POST /api/students` is public, as a declared exception. | **Overrides API-01** (authenticated by default) until an auth ticket exists. The ticket puts authentication out of scope. Approved by the developer. |
| 6 | Student ID | `BIGINT IDENTITY` auto-increment number | **Overrides API-04** (non-guessable identifiers). The ticket asks for an auto-generated ID and the developer chose readability. To revisit when read endpoints are added. |
| 7 | Rate limit (API-35) | None | Org starting point for non-login endpoints. The developer accepted no per-IP limit on this public endpoint (API-33). |
| 8 | Retention (DATA-03) | Kept until deleted. No automatic deletion. | Deleting comes with a later ticket. |
| 9 | Course | Fixed list: Computer Science, Information Technology, Business Administration, Mechanical Engineering, Electrical Engineering | Enforced by the API and a database CHECK constraint. |
| 10 | Enrollment date | Any valid date (past, today or future) | Developer's choice. |
| 11 | Email uniqueness | Trimmed, stored lowercase, unique constraint | Case-insensitive uniqueness without relying on the database collation. |
| 12 | Text column types | `NVARCHAR(n)` with real limits instead of `TEXT` | SQL Server can't put a unique index on unbounded text. The limits match API validation (names 100, email 254, phone 20). |
| 13 | Migrations | Flyway `V1__create_students_table.sql` plus a committed rollback script outside the migration path | The free edition of Flyway has no undo. The rollback script satisfies the "reversible" database convention. |
| 14 | Swagger | springdoc OpenAPI + Swagger UI, enabled in the `local` profile only | Declared per SPRING-08. Satisfies AC5 when running locally. |
| 15 | CSRF | Not applicable | No cookies, sessions or other ambient credentials, so a cross-site request carries nothing a forged one couldn't. Revisit with the auth ticket. |
| 16 | Integration tests | Testcontainers with SQL Server (Docker needed for `./mvnw verify`) | Tests the real schema (AC6) without calling a shared or cloud database. |
| 17 | Date-only fields | `dateOfBirth` and `enrollmentDate` use ISO 8601 calendar dates (`YYYY-MM-DD`) and SQL `DATE` | These are calendar dates, not instants, so the API convention's "with timezone" rule applies to timestamps (`createdAt`) only. |

## Architecture

```
Browser ── Angular app (frontend/, port 4200 in dev)
              │  POST /api/students  (JSON, CORS allowlist)
              ▼
         Spring Boot app (backend/, port 8080)
           web filters: request ID → security headers → CORS
           StudentController → StudentService → StudentRepository (Spring Data JPA)
           @RestControllerAdvice → org error envelope
              │
              ▼
         SQL Server — table students (Flyway-managed)
```

Repository layout:

```
my-first-claude-project/
├── README.md            how to run both apps, prerequisites (Java 25, Node 24, Docker, SQL Server)
├── backend/             Spring Boot app (org layout from backend/java/springboot)
├── frontend/            Angular app (org layout from frontend/angular)
└── docs/specs, docs/plans
```

## Components

### my-first-claude-project

**backend/** — base package `com.example.students`. The package name is open to the builder; keep it consistent.
- `Application.java` — entry point.
- `student/StudentController.java` — `POST /api/students`. Parses the body as `CreateStudentRequest` with `@Valid`, calls the service, and returns 201 with the envelope. HTTP concerns only.
- `student/StudentService.java` — business rules: normalise the email (trim, lowercase), check that date of birth is before today using an injected `Clock` (UTC), check for a duplicate email (`existsByEmail`), save, and map to the response. Uses no web types (SPRING-02).
- `student/StudentRepository.java` — `JpaRepository<Student, Long>` with `existsByEmail(String)`.
- `student/Student.java` — JPA entity mapped to `students`. `createdAt`/`updatedAt` are `OffsetDateTime`, set on persist and update.
- `student/StudentDto.java` — records `CreateStudentRequest` (Bean Validation annotations) and `StudentResponse` (explicit field allowlist, API-26).
- `student/Gender.java` and `student/Course.java` — enums. Course codes: `COMPUTER_SCIENCE`, `INFORMATION_TECHNOLOGY`, `BUSINESS_ADMINISTRATION`, `MECHANICAL_ENGINEERING`, `ELECTRICAL_ENGINEERING`.
- `error/AppError.java`, `ValidationError.java` (400), `ConflictError.java` (409) — the org error hierarchy.
- `error/GlobalExceptionHandler.java` — the only `@RestControllerAdvice`. It maps bean-validation errors, malformed JSON and unknown properties, wrong or invalid enum values and dates, 404, 405, 415, `ConflictError`, and `DataIntegrityViolationException` on `uq_students_email` to the org envelope. Anything else becomes a generic 500. It never returns stack traces.
- `web/RequestIdFilter.java` — generates a UUID request ID (or accepts a well-formed incoming `X-Request-Id`), puts it in MDC, and returns it in the `X-Request-Id` header.
- `web/SecurityHeadersFilter.java` — sets `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `Cache-Control: no-store` and `X-Frame-Options: DENY` on every response. The `Server` header is empty.
- `config/CorsConfig.java` — one `CorsConfigurationSource`. Origins come from `app.cors.allowed-origins`. Methods `POST` and `OPTIONS`, header `Content-Type`, `allowCredentials` false.
- `config/AppProperties.java` — `@ConfigurationProperties` record, `@Validated`.
- `resources/application.yml` — non-secret defaults: `ddl-auto: validate`, `fail-on-unknown-properties: true`, `include-stacktrace: never`, springdoc off. `application-local.yml` turns springdoc on and sets the CORS origin to `http://localhost:4200`.
- `resources/db/migration/V1__create_students_table.sql` and `resources/db/rollback/V1__create_students_table_down.sql`.
- `.env.example` — `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_CORS_ALLOWED_ORIGINS`, with placeholders only.
- JSON structured logging (SPRING-07).

**frontend/**
- `src/app/add-student/add-student.ts` / `.html` / `.spec.ts` — a standalone, OnPush component with a Reactive Form. It holds signals for `isSaving`, `successMessage` and `generalError`, disables Save while saving, and resets the form on success.
- `src/app/add-student/student-validators.ts` — pure validator functions: `pastDate` and `phoneNumber` (pattern `^\+?[0-9 ()-]{7,20}$`). Built-in `required`, `email` and `maxLength` cover the rest.
- `src/app/add-student/student-options.ts` — Gender and Course label/code lists, matching the API enums.
- `src/app/core/api/api-client.ts` — `createStudent(request)` is the only backend call. The base URL comes from an `InjectionToken` fed by `environments/`.
- `src/app/core/api/api-error.ts` — the typed `ApiError` (`status`, `code`, `details`, and a generic user message).
- `src/app/core/api/api.interceptor.ts` — a 10-second timeout. Maps HTTP or network failures to `ApiError`.
- `app.routes.ts` — the root path shows Add Student.
- Bootstrap 5 is added through npm and `angular.json` styles. No Tailwind.

## Interfaces

Only one repo is touched, so there are no interfaces between repos. Within it, the backend provides this API and the frontend uses it:

**`POST /api/students`** — public (declared exception to API-01). `Content-Type: application/json` is required.

Request body (unknown properties are rejected):

| Field | Type | Rules |
|---|---|---|
| `firstName` | string | required, trimmed, 1–100 chars |
| `lastName` | string | required, trimmed, 1–100 chars |
| `email` | string | required, valid email, ≤ 254 chars. Stored trimmed and lowercase. |
| `phoneNumber` | string | required, `^\+?[0-9 ()-]{7,20}$` |
| `dateOfBirth` | string `YYYY-MM-DD` | required, before today (UTC) |
| `gender` | string | required, `MALE` \| `FEMALE` \| `OTHER` |
| `course` | string | required, one of the five course codes |
| `enrollmentDate` | string `YYYY-MM-DD` | required, any valid date |

**201 Created**

```json
{
  "data": {
    "id": 12, "firstName": "Test", "lastName": "Student", "email": "test.student@example.com",
    "phoneNumber": "+1 555 0100", "dateOfBirth": "2004-05-17", "gender": "FEMALE",
    "course": "COMPUTER_SCIENCE", "enrollmentDate": "2027-01-10", "createdAt": "2026-12-18T10:49:35Z"
  },
  "meta": { "requestId": "uuid" }
}
```

**Errors.** Every error uses the org shape `{ "error": { "code", "message", "details": [ { "field", "issue" } ] }, "meta": { "requestId" } }`, and every response carries an `X-Request-Id` header.

| Status | `code` | When | `details` |
|---|---|---|---|
| 400 | `VALIDATION_ERROR` | missing, blank, malformed or out-of-range field; unknown property; invalid enum or date | one entry per failing field (`field` = request property name); `[]` for unreadable JSON |
| 409 | `EMAIL_ALREADY_EXISTS` | email already stored (service check or unique-constraint race) | `[ { "field": "email", "issue": "A student with this email already exists" } ]` |
| 404 | `NOT_FOUND` | unknown route | `[]` |
| 405 | `METHOD_NOT_ALLOWED` | wrong method on `/api/students` | `[]` |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | body isn't `application/json` | `[]` |
| 500 | `INTERNAL_ERROR` | anything unexpected; generic message only | `[]` |

**Database — `students`** (SQL Server, Flyway V1):

| Column | Type | Constraints |
|---|---|---|
| `id` | `BIGINT IDENTITY(1,1)` | `pk_students` primary key |
| `first_name` | `NVARCHAR(100)` | NOT NULL |
| `last_name` | `NVARCHAR(100)` | NOT NULL |
| `email` | `NVARCHAR(254)` | NOT NULL, `uq_students_email` UNIQUE |
| `phone_number` | `NVARCHAR(20)` | NOT NULL |
| `date_of_birth` | `DATE` | NOT NULL |
| `gender` | `NVARCHAR(10)` | NOT NULL, `ck_students_gender` IN ('MALE','FEMALE','OTHER') |
| `course` | `NVARCHAR(50)` | NOT NULL, `ck_students_course` IN (the five codes) |
| `enrollment_date` | `DATE` | NOT NULL |
| `created_at` | `DATETIMEOFFSET` | NOT NULL, default `SYSDATETIMEOFFSET()` |
| `updated_at` | `DATETIMEOFFSET` | NOT NULL, default `SYSDATETIMEOFFSET()` |

The rollback script drops the table. The application's database account needs only read/write access to this table, never an admin account (DATA-31).

## Data flow

1. The user fills in the form. Client validators run on blur and on submit. If any field is invalid, nothing is sent and the field errors are shown.
2. On a valid submit, the component sets `isSaving` and `api-client.createStudent()` posts the JSON (10-second timeout).
3. The backend's `RequestIdFilter` assigns a request ID, and the security headers and CORS are applied.
4. Jackson binds the body to `CreateStudentRequest`. An unknown property or bad JSON gives 400. Bean Validation checks the fields and gives 400 with details.
5. `StudentService` normalises the email, checks the date of birth against `Clock` (400 `VALIDATION_ERROR` on `dateOfBirth` if it isn't in the past), checks `existsByEmail` (409), saves, and logs `Student created` with `studentId` only.
6. The controller returns 201 with the envelope.
7. The frontend shows the success message with the ID and resets the form. On 400 it puts each `details[].issue` on the matching control (any remaining issues go in the general error area). On 409 it puts the duplicate message under Email. Anything else, including a timeout or network error, shows the generic message and keeps the typed values.

Personal data flows from the browser to the API to the `students` table and back in the 201 response to the same browser. It never goes into logs, third parties or caches (DATA-02).

## Error handling

- The org hierarchy is used: `ValidationError` → 400, `ConflictError` → 409, everything unexpected → `INTERNAL_ERROR` 500. Errors are thrown in the service and mapped once in `GlobalExceptionHandler`.
- A unique-constraint violation on `uq_students_email` (two requests racing) is caught in the handler and returned as 409, never 500.
- 4xx responses are logged at WARN with the code and the failing field names only, never values. 5xx are logged at ERROR with the exception and the request ID, never the request body. No log line contains a name, email, phone or date of birth (DATA-33).
- Client error messages are generic. No stack traces, SQL, internal paths or class names (API-24, SPRING-06).
- Missing `DB_URL`, `DB_USERNAME` or `DB_PASSWORD` fails startup (DATA-28). There are no default credentials.
- Frontend: every `HttpClient` failure becomes one typed `ApiError` in the interceptor. The component never shows raw server text other than the `details[].issue` field messages.

## Testing

### my-first-claude-project

**backend** (`./mvnw verify` and `./mvnw spotless:check` must pass)
- `StudentServiceTest` (JUnit 5 + Mockito, fixed `Clock`): saves a valid student and returns its ID (AC1). Email is stored trimmed and lowercase. A duplicate email throws `ConflictError` and nothing is saved (AC3). A date of birth of today or in the future throws `ValidationError` (AC4). A future enrollment date is accepted.
- `StudentControllerTest` (`@WebMvcTest` + MockMvc): 201 envelope and `X-Request-Id` (AC1). Each missing required field gives 400 `VALIDATION_ERROR` with that field in `details` (AC2). A malformed email gives 400 (AC4). An unknown property, an invalid gender or course, and malformed JSON each give 400. 409 has an `email` detail (AC3). A non-JSON body gives 415. A wrong method gives 405.
- `StudentCreateIntegrationTest` (`@SpringBootTest` + Testcontainers SQL Server, Flyway applied): POST creates a row with a generated ID (AC1). A second POST with the same email in different case gives 409. A schema check through `INFORMATION_SCHEMA` confirms the `id` primary key and the `uq_students_email` unique constraint (AC6).
- `OpenApiDocsTest` (`local` profile): `/v3/api-docs` documents `POST /api/students` and Swagger UI is reachable (AC5).
- Log check: a test asserts that no captured log line from a create request contains the submitted email or phone.
- Test data uses fake values only (`@example.com`, `555` numbers).

**frontend** (`npm run lint`, `npm test`, `npm run build`, `npx prettier --check .` must pass)
- `student-validators.spec.ts`: `pastDate` rejects today and future dates. `phoneNumber` accepts and rejects sample formats.
- `add-student.spec.ts` (TestBed, API client replaced through a provider): submitting empty shows a required error on every field and calls no API (AC2). A malformed email and a future date of birth show their messages (AC4). A valid submit calls `createStudent` with the expected payload, shows the success message with the ID and clears the form (AC1). Save is disabled while saving. A 400 response puts its details on the matching fields (AC2). A 409 shows "A student with this email already exists" under Email (AC3). A 500 or timeout shows the generic message and keeps the values.
- The real backend is never called.

## Out of scope

- Listing, viewing, editing, deleting and searching students, and any `GET`/`PUT`/`DELETE` endpoints.
- Authentication, roles, CSRF tokens and rate limiting (decided above, to revisit with an auth ticket).
- Soft-delete (`deleted_at`) and a retention or deletion job. They come with the delete feature.
- Payments and reporting.
- Deployment, CI pipelines and production configuration beyond environment variables.
