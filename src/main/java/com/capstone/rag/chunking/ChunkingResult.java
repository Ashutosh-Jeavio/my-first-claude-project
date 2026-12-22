package com.capstone.rag.chunking;

import java.util.List;

/** The chunks to store and the chunks to quarantine. */
public record ChunkingResult(List<Chunk> accepted, List<QuarantinedChunk> quarantined) {}
