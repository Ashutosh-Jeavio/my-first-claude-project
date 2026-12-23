# TKT-9 RAG evaluation (AC2, AC4)

A person with the service keys runs this and fills in the tables before the pull request is merged.
Overlap stays 50 either way.

## How to run

1. Set `VOYAGE_API_KEY`, `GEMINI_API_KEY`, `ANTHROPIC_API_KEY`, `RAG_AUDIT_HMAC_KEY`,
   `PGVECTOR_URL`, `PGVECTOR_USER` and `PGVECTOR_PASSWORD` in the environment or in `.env`.
2. Create the sidecar's environment once:
   `python -m venv eval/sidecar/.venv`, then install with that environment's Python:
   `python -m pip install --require-hashes -r eval/sidecar/requirements.txt`.
3. Use a database that may receive the made-up evaluation documents (tenant `eval`), with port 8080
   free.
4. Run `scripts/eval/run_full_eval.sh --label=baseline-1`.
5. Run `scripts/eval/run_full_eval.sh --label=baseline-2`.
6. Run `scripts/eval/run_full_eval.sh --overlap=10 --label=overlap-10`.
7. Compare, giving each run's `target/eval/<timestamp>/metrics.json`, with the sidecar's Python:
   `python eval/sidecar/ragas_eval.py compare --baseline <baseline-1> --baseline <baseline-2> --candidate <overlap-10>`.

8. The database still holds the chunks made with overlap 10, and `run_rag_evals` doesn't reload the
   documents. Load them again at overlap 50, or throw the database away. To load them, leave
   `RAG_CHUNKING_OVERLAP` unset, put the variables from step 1 in the environment (the app doesn't
   read `.env`) and run
   `java -jar target/rag-system-*.jar --spring.profiles.active=eval --rag.evaluation.mode=ingest-only`.

A candidate is worse when a gated score falls below the baselines' mean by more than the two
baselines differ.

Run details: date ______, commit ______, judge model ______.

## Results

| Measure | Baseline 1 | Baseline 2 | Overlap 10 | Difference |
|---|---|---|---|---|
| RAGAS faithfulness | | | | |
| RAGAS context precision | | | | |
| RAGAS answer relevancy | | | | |
| Judge faithfulness | | | | |
| Judge completeness | | | | |
| Judge appropriate uncertainty | | | | |
| Refusals (correct / wrong / missed) | | | | |
| Unscored questions | | | | |

## Conclusion

______
