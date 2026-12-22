package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.QuarantinedChunk;
import com.capstone.rag.embedding.EmbeddedChunk;
import java.util.List;

/** Everything that replaces what is stored about a document. */
record Replacement(
    SourceRecord record, List<EmbeddedChunk> chunks, List<QuarantinedChunk> quarantined) {}
