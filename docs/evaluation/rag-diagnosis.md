# RAG diagnosis table

What to do for each pattern of evaluation scores. Precision is context precision; faithfulness,
precision and relevancy are the RAGAS scores, completeness and appropriate uncertainty the judge's.

| Pattern | Likely cause | Corrective action |
|---|---|---|
| Low precision, high faithfulness | Retrieval brings in irrelevant passages, and the model copes | Raise `rag.retrieval.similarity-threshold` or lower `rag.retrieval.top-k` |
| High precision, low faithfulness | The model adds things the passages don't say | Tighten `prompts/answer-system.st`, check the temperature |
| Both low | Wrong passages lead to wrong answers | Fix retrieval first, then measure again |
| Both high, low relevancy | Answers are true but off the question | Review the answer prompt's task instructions |
| Many wrong refusals | Threshold too strict, or documents not loaded | Check the similarities with `query_vectors`, then lower the threshold |
| High faithfulness, low completeness | Facts cut at chunk edges, or too few passages | Raise `rag.chunking.overlap` or `rag.retrieval.top-k` |
| Low appropriate uncertainty | The model answers without support | Strengthen the fallback instruction in the prompt |
| Run `incomplete` | An outage or a rate limit, not quality | Run it again before changing anything |

An `incomplete` run lists its reasons in `gate.failures`. `faithfulness has no scored question` means
every answerable question was refused: see Many wrong refusals.
