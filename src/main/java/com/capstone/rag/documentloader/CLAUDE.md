# documentloader

## Role
Loads one document from an allowlisted source and extracts its text, display name and page starts.

## Spec
`docs/components/01-document-loader.md`

## Allowed dependencies
Spring AI `TikaDocumentReader`, `screening`, `config`, Tika, PDFBox, POI, jsoup.

## Forbidden
Importing `chunking`, `embedding` or `vectorstore`; network calls; `ChatModel`.

## Security rules
RAG-01, RAG-02, RAG-03, RAG-04, RAG-05, RAG-07, RAG-08, DATA-13.
