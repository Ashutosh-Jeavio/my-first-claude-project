package com.capstone.rag.query;

import com.capstone.rag.contextbuilder.ContextAssembler;
import com.capstone.rag.generation.AnswerGenerator;
import com.capstone.rag.queryembedding.QueryEmbedder;
import com.capstone.rag.retrieval.Retriever;
import org.springframework.stereotype.Component;

/** The four query components, in the order a question passes through them. */
@Component
record QueryStages(
    QueryEmbedder embedder,
    Retriever retriever,
    ContextAssembler assembler,
    AnswerGenerator generator) {}
