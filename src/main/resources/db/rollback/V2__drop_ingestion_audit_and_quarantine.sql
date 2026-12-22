-- Run by hand to undo V2.
DROP INDEX IF EXISTS idx_document_chunks_document_id;
DROP TABLE IF EXISTS quarantined_items;
DROP TABLE IF EXISTS ingestion_audit_records;
