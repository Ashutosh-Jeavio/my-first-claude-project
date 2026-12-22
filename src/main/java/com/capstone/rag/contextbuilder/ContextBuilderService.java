package com.capstone.rag.contextbuilder;

import com.capstone.rag.retrieval.RetrievedChunk;
import com.capstone.rag.retrieval.SourceRef;
import com.capstone.rag.screening.DelimiterEscaper;
import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.SensitiveDataRedactor;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.stereotype.Component;

/** Spec 07: rescans, redacts, escapes and numbers the chunks, within a token budget. */
@Component
public class ContextBuilderService implements ContextAssembler {

  private static final int MAX_TOKENS = 8000;
  private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}[\\p{Cc}&&[^\\s\\u0085]]]");
  private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}\\u0085]+");
  private static final Logger LOG = LoggerFactory.getLogger(ContextBuilderService.class);

  private final InjectionScanner scanner;
  private final SensitiveDataRedactor redactor;
  private final TokenCountEstimator tokens = new JTokkitTokenCountEstimator();

  public ContextBuilderService(InjectionScanner scanner, SensitiveDataRedactor redactor) {
    this.scanner = scanner;
    this.redactor = redactor;
  }

  @Override
  public BuiltContext build(List<RetrievedChunk> chunks, ContextPolicy policy) {
    if (policy.maxContextTokens() < 1 || policy.maxContextTokens() > MAX_TOKENS) {
      throw new IllegalArgumentException("The context budget must be 1 to " + MAX_TOKENS);
    }
    List<ContextEntry> entries = new ArrayList<>();
    List<String> lines = new ArrayList<>();
    BuiltContext built = BuiltContext.empty();
    int dropped = 0;
    for (RetrievedChunk retrieved : chunks) {
      if (scanner.scan(retrieved.chunk().text()).isStrongMatch()) {
        dropped++;
        continue;
      }
      SourceRef source = retrieved.source();
      int number = entries.size() + 1;
      lines.add(line(number, retrieved));
      String block = "<context>\n" + String.join("\n", lines) + "\n</context>";
      int size = tokens.estimate(block);
      if (size > policy.maxContextTokens()) {
        break;
      }
      entries.add(
          new ContextEntry(
              number,
              retrieved.chunk().chunkId(),
              source.documentId(),
              source.documentName(),
              source.page()));
      built = new BuiltContext(List.copyOf(entries), block, size);
    }
    if (dropped > 0) {
      LOG.warn("Context chunks dropped: rule=RAG-16 count={}", dropped);
    }
    return built;
  }

  private String line(int number, RetrievedChunk retrieved) {
    SourceRef source = retrieved.source();
    String page = source.page() == null ? "" : ", page " + source.page();
    return "["
        + number
        + "] "
        + oneLine(redactor.redact(retrieved.chunk().text()).text())
        + " - Source: "
        + oneLine(source.documentName())
        + page;
  }

  // One line per entry, so text can't pose as another entry.
  private static String oneLine(String text) {
    String visible = INVISIBLE.matcher(text).replaceAll("");
    return DelimiterEscaper.escape(SPACES.matcher(visible).replaceAll(" ").strip());
  }
}
