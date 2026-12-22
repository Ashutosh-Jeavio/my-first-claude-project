# retrieval

## Role
Finds the chunks a requester may see.

## Spec
`docs/components/06-retrieval.md`

## Allowed dependencies
`vectorstore` and `queryembedding` APIs.

## Forbidden
`ChatModel`; filtering only after retrieval.

## Security rules
RAG-14, RAG-15, RAG-17, RAG-21, RAG-23, RAG-24, RAG-25, DATA-03.
