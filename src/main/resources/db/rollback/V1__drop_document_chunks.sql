-- Run by hand to undo V1. The vector extension stays.
DROP INDEX IF EXISTS idx_document_chunks_embedding;
DROP TABLE IF EXISTS document_chunks;
