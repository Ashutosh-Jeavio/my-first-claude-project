package com.capstone.rag.chunking;

import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.ScanResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Scans each chunk and each boundary between chunks (RAG-06, RAG-10, RAG-11). */
@Component
class ChunkScreener {

  private static final Logger LOG = LoggerFactory.getLogger(ChunkScreener.class);
  private static final double MAX_WEAK_DENSITY = 0.05;
  private static final int MIN_BOUNDARY_TOKENS = 50;

  private final InjectionScanner scanner;

  ChunkScreener(InjectionScanner scanner) {
    this.scanner = scanner;
  }

  ChunkingResult screen(List<Chunk> chunks, int overlap) {
    List<Set<String>> flags = chunks.stream().map(this::flags).toList();
    flagBoundaries(chunks, Math.max(MIN_BOUNDARY_TOKENS, overlap), flags);
    List<Chunk> accepted = new ArrayList<>();
    List<QuarantinedChunk> quarantined = new ArrayList<>();
    for (int index = 0; index < chunks.size(); index++) {
      Chunk chunk = chunks.get(index);
      Set<String> rules = flags.get(index);
      if (rules.isEmpty()) {
        accepted.add(chunk);
      } else {
        LOG.warn(
            "Chunk quarantined: document={} ordinal={} rules={} count={}",
            chunk.documentId(),
            chunk.ordinal(),
            rules,
            rules.size());
        quarantined.add(new QuarantinedChunk(chunk, Set.copyOf(rules)));
      }
    }
    return new ChunkingResult(List.copyOf(accepted), List.copyOf(quarantined));
  }

  private Set<String> flags(Chunk chunk) {
    ScanResult scan = scanner.scan(chunk.text());
    Set<String> rules = new TreeSet<>();
    if (scan.isStrongMatch()) {
      rules.add("RAG-06");
    }
    if (scan.weakDensity() > MAX_WEAK_DENSITY) {
      rules.add("RAG-11");
    }
    return rules;
  }

  private void flagBoundaries(List<Chunk> chunks, int tokens, List<Set<String>> flags) {
    for (int index = 0; index + 1 < chunks.size(); index++) {
      String span =
          last(chunks.get(index).text(), tokens) + first(chunks.get(index + 1).text(), tokens);
      if (scanner.scan(span).isStrongMatch()) {
        flags.get(index).add("RAG-10");
        flags.get(index + 1).add("RAG-10");
      }
    }
  }

  private static String first(String text, int tokens) {
    return text.substring(0, TokenWindows.spans(text, tokens, 0).get(0).end());
  }

  private static String last(String text, int tokens) {
    return text.substring(TokenWindows.tailStart(text, tokens));
  }
}
