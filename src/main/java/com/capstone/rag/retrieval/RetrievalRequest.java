package com.capstone.rag.retrieval;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.queryembedding.ScreenedQuestion;

public record RetrievalRequest(
    ScreenedQuestion question, CallerIdentity caller, RetrievalSettings settings) {}
