# chunking

## Role
Splits documents into chunks and screens them for injection.

## Spec
`docs/components/02-chunking.md`

## Allowed dependencies
`documentloader` types, `config.RagProperties`, `JTokkitTokenCountEstimator`.

## Forbidden
`embedding`, `vectorstore`, `ChatModel`.

## Security rules
RAG-06, RAG-10, RAG-11, RAG-13.
