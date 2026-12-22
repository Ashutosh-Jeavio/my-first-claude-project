package com.capstone.rag.documentloader;

import java.net.URI;
import java.util.Objects;

/** A file to ingest. {@code checksum} is null or {@code sha256:<64 lowercase hex>}. */
public record DocumentSource(String connectorId, URI uri, String checksum) {

  public DocumentSource {
    Objects.requireNonNull(connectorId, "connectorId");
    Objects.requireNonNull(uri, "uri");
  }
}
