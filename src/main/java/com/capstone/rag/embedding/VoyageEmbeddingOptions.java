package com.capstone.rag.embedding;

import org.springframework.ai.embedding.EmbeddingOptions;

/** Per-call Voyage options. The model and dimensions always come from configuration. */
public final class VoyageEmbeddingOptions implements EmbeddingOptions {

  /** How Voyage should treat the input text. */
  public enum InputType {
    DOCUMENT,
    QUERY
  }

  private final InputType inputType;

  private VoyageEmbeddingOptions(InputType inputType) {
    this.inputType = inputType;
  }

  public static VoyageEmbeddingOptions document() {
    return new VoyageEmbeddingOptions(InputType.DOCUMENT);
  }

  public static VoyageEmbeddingOptions query() {
    return new VoyageEmbeddingOptions(InputType.QUERY);
  }

  public InputType inputType() {
    return inputType;
  }

  @Override
  public String getModel() {
    return null;
  }

  @Override
  public Integer getDimensions() {
    return null;
  }
}
