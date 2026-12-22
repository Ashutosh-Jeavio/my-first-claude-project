package com.capstone.rag.screening;

import java.util.List;

/** A redaction result with positions in the original text carried into the redacted text. */
public record OffsetRedaction(RedactionResult result, List<Integer> offsets) {}
