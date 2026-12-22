# query

## Role
`POST /api/query`: the flow from a question to a cited answer, and its retrieval audit.

## Spec
`docs/specs/TKT-8-query-pipeline-design.md`

## Allowed dependencies
The four query component APIs, `web`, `config`, `JdbcTemplate` (inserts into `retrieval_audit_records` only).

## Forbidden
Taking a tenant, role or filter from the request; `ChatClient`; logging questions or answers.

## Security rules
API-07, API-11, API-12, RAG-14, RAG-23, DATA-33.
