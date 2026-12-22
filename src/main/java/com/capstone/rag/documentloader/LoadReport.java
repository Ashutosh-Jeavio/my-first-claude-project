package com.capstone.rag.documentloader;

import java.util.List;
import java.util.Map;

/** Scan results of one load, for the audit record. */
public record LoadReport(
    String documentHash,
    String contentType,
    Map<String, Integer> redactions,
    List<String> rulesChecked) {}
