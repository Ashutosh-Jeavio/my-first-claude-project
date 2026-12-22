# screening

## Role
Shared screening for ingestion: injection patterns, hidden-text detectors and redaction of personal
data and secrets.

## Spec
`docs/specs/TKT-7-document-ingestion-pipeline-design.md`

## Allowed dependencies
`config`, libphonenumber, jsoup, PDFBox, POI, XMLBeans,
JTokkit.

## Forbidden
Importing another component package; returning or logging matched text.

## Security rules
RAG-06, RAG-08, RAG-11, DATA-13, DATA-15, DATA-23, DATA-25.
