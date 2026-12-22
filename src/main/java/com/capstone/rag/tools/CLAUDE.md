# tools

## Role
Read-only developer tools run by the `tools` profile.

## Spec
`.claude/tools.json`

## Allowed dependencies
Read-only use of `JdbcTemplate`, `EmbeddingModel`, `RagProperties` and `VoyageProperties`.

## Forbidden
Writing to the database; printing anything but the result JSON to stdout; SQL built from input.

## Security rules
RAG-22, DATA-33.
