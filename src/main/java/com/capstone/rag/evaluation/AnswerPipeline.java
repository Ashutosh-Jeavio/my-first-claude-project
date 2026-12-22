package com.capstone.rag.evaluation;

import com.capstone.rag.contextbuilder.ContextAssembler;
import com.capstone.rag.generation.AnswerGenerator;
import com.capstone.rag.queryembedding.QueryEmbedder;
import com.capstone.rag.retrieval.Retriever;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** The query components the evaluation runs a question through. */
@Component
@Profile("eval")
record AnswerPipeline(
    QueryEmbedder embedder,
    Retriever retriever,
    ContextAssembler assembler,
    AnswerGenerator generator) {}
