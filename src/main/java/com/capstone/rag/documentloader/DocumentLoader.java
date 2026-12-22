package com.capstone.rag.documentloader;

/** Loads one document from an allowlisted source, screened and redacted. */
public interface DocumentLoader {

  LoadedDocument load(DocumentSource source);
}
