package com.capstone.rag.query;

/** One cited source. {@code page} is null for a format without pages. */
public record Citation(int number, String documentName, Integer page) {}
