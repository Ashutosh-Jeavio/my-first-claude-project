# evaluation

## Role
Runs the AC7 evaluation under the `eval` profile.

## Spec
`docs/specs/TKT-8-query-pipeline-design.md`

## Allowed dependencies
The query component APIs, `ingestion`, `config`, `UngroundedAnswerGenerator`, PDFBox, POI, jsoup.

## Forbidden
Being active outside the `eval` profile; real or personal data in the corpus.

## Security rules
DATA-37, DATA-38, DATA-33.
