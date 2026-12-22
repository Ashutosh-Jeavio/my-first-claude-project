package com.capstone.rag.documentloader;

import com.capstone.rag.config.IngestionProperties;
import java.nio.file.Path;

/**
 * Where a source points. {@code connector} is null when unknown; {@code file} and {@code
 * relativePath} are null when the URI isn't a file inside the connector's root.
 */
public record SourceLocation(
    String documentId, IngestionProperties.Connector connector, Path file, String relativePath) {}
