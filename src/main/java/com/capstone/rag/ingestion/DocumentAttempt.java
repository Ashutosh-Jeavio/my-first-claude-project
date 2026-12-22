package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.ChunkingResult;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.documentloader.LoadedDocument;
import com.capstone.rag.documentloader.SourceLocation;
import com.capstone.rag.screening.InjectionPatternLibrary;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** What is known so far about one source, for its audit row and quarantine pointers. */
class DocumentAttempt {

  private final String connectorId;
  private String documentId;
  private String sourcePath;
  private String documentHash;
  private Map<String, Integer> redactions = Map.of();
  private Map<String, Integer> rules = Map.of();
  private LoadedDocument loaded;

  DocumentAttempt(DocumentSource source, String fallbackDocumentId) {
    this.connectorId = source.connectorId();
    this.documentId = fallbackDocumentId;
  }

  void located(SourceLocation location) {
    documentId = location.documentId();
    sourcePath = location.relativePath();
  }

  void loaded(LoadedDocument document) {
    loaded = document;
    documentHash = document.report().documentHash();
    redactions = document.report().redactions();
  }

  void chunked(ChunkingResult result) {
    Map<String, Integer> flagged = new TreeMap<>();
    result
        .quarantined()
        .forEach(chunk -> chunk.ruleIds().forEach(rule -> flagged.merge(rule, 1, Integer::sum)));
    rules = flagged;
  }

  /** Records what a failed step reported; a null hash leaves the known one. */
  void failedWith(String hash, Map<String, Integer> matches) {
    if (hash != null) {
      documentHash = hash;
    }
    if (!matches.isEmpty()) {
      rules = matches;
    }
  }

  String documentId() {
    return documentId;
  }

  SourceDocument source() {
    return new SourceDocument(documentId, connectorId, sourcePath, documentHash);
  }

  /** The source record of the loaded document. */
  SourceRecord record() {
    return new SourceRecord(
        documentId,
        connectorId,
        loaded.displayName(),
        loaded.report().contentType(),
        loaded.pageStarts(),
        documentHash);
  }

  AuditEntry entry(Decision decision, String reasonCode, int stored, int quarantined) {
    Map<String, Object> scanResults = new LinkedHashMap<>();
    scanResults.put("libraryVersion", InjectionPatternLibrary.VERSION);
    scanResults.put("rules", rules);
    scanResults.put("redactions", redactions);
    return new AuditEntry(
        connectorId,
        documentId,
        documentHash,
        decision,
        reasonCode,
        scanResults,
        stored,
        quarantined);
  }
}
