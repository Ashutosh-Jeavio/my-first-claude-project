CREATE TABLE ingestion_audit_records (
    id uuid PRIMARY KEY,
    connector_id text NOT NULL,
    document_id text NOT NULL,
    document_hash text,
    decision text NOT NULL CHECK (decision IN ('accepted','rejected','quarantined','failed')),
    reason_code text,
    scan_results jsonb NOT NULL DEFAULT '{}'::jsonb,
    stored_chunk_count int NOT NULL DEFAULT 0,
    quarantined_chunk_count int NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_ingestion_audit_records_document_id ON ingestion_audit_records (document_id);
CREATE INDEX idx_ingestion_audit_records_created_at ON ingestion_audit_records (created_at);

CREATE TABLE quarantined_items (
    id uuid PRIMARY KEY,
    document_id text NOT NULL,
    connector_id text NOT NULL,
    source_path text NOT NULL,
    document_hash text NOT NULL,
    scope text NOT NULL CHECK (scope IN ('document','chunk')),
    chunk_index int,
    char_start int,
    char_end int,
    rule_ids text[] NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((scope = 'chunk' AND chunk_index IS NOT NULL AND char_start IS NOT NULL AND char_end IS NOT NULL)
        OR (scope = 'document' AND chunk_index IS NULL AND char_start IS NULL AND char_end IS NULL))
);
CREATE INDEX idx_quarantined_items_document_id ON quarantined_items (document_id);
CREATE INDEX idx_quarantined_items_created_at ON quarantined_items (created_at);

CREATE INDEX idx_document_chunks_document_id ON document_chunks ((metadata->>'document_id'));
