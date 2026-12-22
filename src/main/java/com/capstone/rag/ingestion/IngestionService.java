package com.capstone.rag.ingestion;

import com.capstone.rag.documentloader.DocumentSource;
import java.util.List;

/** Ingests a batch of documents, one outcome per source. */
public interface IngestionService {

  IngestionReport ingest(List<DocumentSource> sources);
}
