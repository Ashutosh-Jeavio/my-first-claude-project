# ingestion

## Role
Runs load, chunk, embed and store for each document, isolating failures, keeping quarantine rows and
writing one audit row per attempt.

## Spec
`docs/specs/TKT-7-document-ingestion-pipeline-design.md`

## Allowed dependencies
`documentloader`, `chunking`, `embedding`, `vectorstore`, `screening`, `config`.

## Forbidden
Being imported by any other package; logging text, metadata values or paths.

## Security rules
RAG-05, RAG-13, DATA-03, DATA-33.
