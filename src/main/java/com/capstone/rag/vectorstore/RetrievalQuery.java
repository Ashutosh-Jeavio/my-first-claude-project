package com.capstone.rag.vectorstore;

import com.capstone.rag.config.SensitivityLabel;
import java.util.Set;

/** A similarity search with its access filters, all of which are required (RAG-14). */
public record RetrievalQuery(
    float[] vector,
    int topK,
    double similarityThreshold,
    String tenantId,
    Set<SensitivityLabel> allowedLabels,
    Set<String> roles) {}
