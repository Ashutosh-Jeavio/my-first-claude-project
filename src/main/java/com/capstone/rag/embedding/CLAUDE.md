# embedding

## Role
Turns text into vectors through Voyage AI.

## Spec
`docs/components/03-embedding.md`

## Allowed dependencies
Spring AI `EmbeddingModel`, `chunking` types, `config`.

## Forbidden
`ChatModel`, vector store access, raw HTTP outside `VoyageEmbeddingModel`.

## Security rules
DATA-13, DATA-33.
