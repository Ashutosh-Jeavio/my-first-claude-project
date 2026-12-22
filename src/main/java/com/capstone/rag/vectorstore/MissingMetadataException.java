package com.capstone.rag.vectorstore;

/** A chunk lacks an access field (RAG-04). Messages name the field, never its value. */
public class MissingMetadataException extends RuntimeException {

  public MissingMetadataException(String message) {
    super(message);
  }
}
