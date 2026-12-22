-- What a citation shows for a stored document, and the record behind each chunk (RAG-17).
CREATE TABLE source_documents (
    id uuid PRIMARY KEY,
    document_id text NOT NULL UNIQUE,
    connector_id text NOT NULL,
    display_name text NOT NULL,
    content_type text NOT NULL,
    page_starts int[],
    document_hash text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- One row per question: keyed hashes, filters and IDs, never text (RAG-23).
CREATE TABLE retrieval_audit_records (
    id uuid PRIMARY KEY,
    request_id uuid NOT NULL,
    query_hash text NOT NULL,
    caller_hash text NOT NULL,
    tenant_hash text NOT NULL,
    filters jsonb NOT NULL,
    retrieved jsonb NOT NULL DEFAULT '[]'::jsonb,
    dropped jsonb NOT NULL DEFAULT '[]'::jsonb,
    injected jsonb NOT NULL DEFAULT '[]'::jsonb,
    outcome text NOT NULL CHECK (outcome IN
        ('answered','no_context','not_grounded','rejected','rate_limited','withheld','failed')),
    latency_ms bigint NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_retrieval_audit_records_created_at ON retrieval_audit_records (created_at);
