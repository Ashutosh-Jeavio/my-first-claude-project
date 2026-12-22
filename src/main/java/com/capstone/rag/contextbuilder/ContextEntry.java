package com.capstone.rag.contextbuilder;

public record ContextEntry(
    int number, String chunkId, String documentId, String documentName, Integer page) {}
