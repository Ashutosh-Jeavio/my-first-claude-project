# vectorstore

## Role
Stores chunks and searches them by similarity.

## Spec
`docs/components/04-vector-store.md`

## Allowed dependencies
Spring AI `VectorStore`/`PgVectorStore`, `JdbcTemplate`, `embedding` and `chunking` types,
`config`. `PrecomputedEmbeddingModel` is a local lookup of vectors already computed, not an
embedding call.

## Forbidden
Calling an `EmbeddingModel` or `ChatModel`; SQL built from input.

## Security rules
RAG-04, DATA-03, DATA-08, DATA-14.
