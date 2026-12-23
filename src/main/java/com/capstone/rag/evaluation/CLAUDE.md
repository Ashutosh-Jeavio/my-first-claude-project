# evaluation

## Role
Runs under the `eval` profile, in the mode `rag.evaluation.mode` names: `full` (default) runs the
TKT-8 query evaluation; `ingest-only` loads `eval/corpus` and `eval/corpus-long` for the evaluation
sidecar (`eval/sidecar`) and stops. The sidecar asks its questions of the app started with the
`eval-api` profile (this machine only, one caller).

## Spec
`docs/specs/TKT-8-query-pipeline-design.md`, `docs/specs/TKT-9-rag-evaluation-pipeline-design.md`

## Allowed dependencies
The query component APIs, `ingestion`, `config`, `UngroundedAnswerGenerator`, PDFBox, POI, jsoup.

## Forbidden
Being active outside the `eval` profile; real or personal data in the corpus.

## Security rules
DATA-37, DATA-38, DATA-33.
