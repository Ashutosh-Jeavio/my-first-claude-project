# TKT-8 query evaluation (AC7)

A person runs this with real keys and fills in the tables before the pull request is merged.

## How to run

1. Set `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `RAG_AUDIT_HMAC_KEY`, `PGVECTOR_URL`, `PGVECTOR_USER` and
   `PGVECTOR_PASSWORD` in the environment or in `.env`.
2. Use a database that may receive the made-up evaluation documents (tenant `eval`).
3. Run `scripts/eval/run_query_eval.sh`.
4. Open `target/eval/results-<timestamp>.json`.

The run renders `eval/corpus`, ingests it, asks the 20 questions of `eval/questions.json` at k = 3,
5 and 7, then asks the domain-specific questions again without retrieval. `citationCorrect` and
`fallbackCorrect` are computed. Grounding is judged by the person.

Run details: date ______, commit ______, similarity threshold ______.

## Grounding (k = 5)

| Question | Grounded / partly / not | Note |
|---|---|---|
| q01 | | |
| q02 | | |
| q03 | | |
| q04 | | |
| q05 | | |
| q06 | | |
| q07 | | |
| q08 | | |
| q09 | | |
| q10 | | |
| q11 | | |
| q12 | | |
| q13 | | |
| q14 | | |
| q15 | | |
| q16 | | |
| q17 | | |
| q18 | | |
| q19 | | |
| q20 | | |

## Citation and fallback correctness

| k | Citations correct / checked | Fallback correct / 20 | Errors |
|---|---|---|---|
| 3 | | | |
| 5 | | | |
| 7 | | | |

## k = 3 against k = 7

| Question | What differs | Which is better |
|---|---|---|
| | | |

## Without retrieval, beside the grounded answer

| Question | Grounded answer (k = 5) | No-retrieval answer |
|---|---|---|
| q05 | | |
| q06 | | |
| q13 | | |
| q14 | | |

## Similarity threshold

Does 0.75 suit the similarities seen (answerable questions retrieve their document, unanswerable
ones retrieve nothing)? If not, which value would, and why?
