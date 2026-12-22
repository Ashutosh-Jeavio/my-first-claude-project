# tools

## Role
Read-only developer tools run by the `tools` profile.

## Spec
`.claude/tools.json`

## Allowed dependencies
Read-only use of `JdbcTemplate`, `EmbeddingModel`, `RagProperties`, `VoyageProperties`,
`RetrievalProperties` and `chunking.PageNumbers`. `run_ingestion_test` only reads test report files;
the tests write only to their own throwaway container, never the application's database.

## Forbidden
Writing to the database; printing anything but the result JSON to stdout; SQL built from input.

## Security rules
RAG-22, DATA-33.
