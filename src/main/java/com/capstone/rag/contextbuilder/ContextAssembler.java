package com.capstone.rag.contextbuilder;

import com.capstone.rag.retrieval.RetrievedChunk;
import java.util.List;

/** Turns retrieved chunks into the numbered data block the model reads. */
public interface ContextAssembler {

  BuiltContext build(List<RetrievedChunk> chunks, ContextPolicy policy);
}
