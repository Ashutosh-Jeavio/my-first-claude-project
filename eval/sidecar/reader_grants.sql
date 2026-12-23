-- The only access the evaluation reader has. create_reader.py and EvalReaderGrantsIT both run this.
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM rag_eval_reader;
GRANT SELECT (request_id, injected) ON retrieval_audit_records TO rag_eval_reader;
GRANT SELECT (id, content) ON document_chunks TO rag_eval_reader;
