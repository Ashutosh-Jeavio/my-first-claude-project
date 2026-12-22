package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.Chunker;
import com.capstone.rag.documentloader.DocumentLoader;
import com.capstone.rag.embedding.ChunkEmbedder;
import org.springframework.stereotype.Component;

/** The three steps before anything is written. */
@Component
record IngestionPipeline(DocumentLoader loader, Chunker chunker, ChunkEmbedder embedder) {}
