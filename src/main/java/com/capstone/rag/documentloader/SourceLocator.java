package com.capstone.rag.documentloader;

import com.capstone.rag.config.IngestionProperties;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.stereotype.Component;

/** Resolves a source to a real path inside its connector's root, and to its document ID. */
@Component
public class SourceLocator {

  private final IngestionProperties properties;

  public SourceLocator(IngestionProperties properties) {
    this.properties = properties;
  }

  public SourceLocation locate(DocumentSource source) {
    IngestionProperties.Connector connector =
        properties.connector(source.connectorId()).orElse(null);
    Path file = connector == null ? null : insideRoot(connector, source.uri());
    if (file == null) {
      String id = documentId(source.connectorId(), uriPath(source.uri()));
      return new SourceLocation(id, connector, null, null);
    }
    String relative = relativePath(connector, file);
    return new SourceLocation(
        documentId(source.connectorId(), relative), connector, file, relative);
  }

  private static String documentId(String connectorId, String path) {
    return Digests.sha256Hex((connectorId + "\n" + path).getBytes(StandardCharsets.UTF_8));
  }

  private static String uriPath(URI uri) {
    String path = uri.normalize().getPath();
    return path == null ? uri.toString() : path;
  }

  private static String relativePath(IngestionProperties.Connector connector, Path file) {
    try {
      return Path.of(connector.root()).toRealPath().relativize(file).toString().replace('\\', '/');
    } catch (IOException gone) {
      throw new IllegalStateException("A connector root is no longer readable");
    }
  }

  // A URI with a host would reach over the network (a UNC share), so only local files are read.
  private static Path insideRoot(IngestionProperties.Connector connector, URI uri) {
    if (!"file".equalsIgnoreCase(uri.getScheme()) || uri.getRawAuthority() != null) {
      return null;
    }
    try {
      Path root = Path.of(connector.root()).toRealPath();
      Path resolved = resolve(Path.of(uri));
      return resolved.startsWith(root) && !resolved.equals(root) ? resolved : null;
    } catch (IOException | IllegalArgumentException unreadable) {
      return null;
    }
  }

  // Real-paths the nearest existing ancestor, so ".." and links resolve even for a missing file.
  private static Path resolve(Path requested) throws IOException {
    Path existing = requested.toAbsolutePath();
    while (existing.getParent() != null && !Files.exists(existing)) {
      existing = existing.getParent();
    }
    Path rest = existing.relativize(requested.toAbsolutePath());
    return existing.toRealPath().resolve(rest).normalize();
  }
}
