package com.capstone.rag.queryembedding;

import com.capstone.rag.config.KeyedHasher;
import com.capstone.rag.config.RagProperties;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import com.capstone.rag.embedding.VoyageEmbeddingOptions;
import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.RedactionResult;
import com.capstone.rag.screening.ScanResult;
import com.capstone.rag.screening.SensitiveDataRedactor;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.stereotype.Component;

/** Spec 05: never logs the question or its vector. */
@Component
public class QueryEmbeddingService implements QueryEmbedder {

  private static final int MAX_TOKENS = 256;
  private static final Pattern BASE64_RUN = Pattern.compile("[A-Za-z0-9+/]{16,}={0,2}");
  private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}[\\p{Cc}&&[^\\s]]]");
  private static final Logger LOG = LoggerFactory.getLogger(QueryEmbeddingService.class);
  private static final Logger SECURITY = LoggerFactory.getLogger("SECURITY");

  private final EmbeddingModel model;
  private final InjectionScanner scanner;
  private final SensitiveDataRedactor redactor;
  private final KeyedHasher hasher;
  private final RagProperties.Embedding settings;
  private final Encoding encoding =
      Encodings.newDefaultEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

  public QueryEmbeddingService(
      EmbeddingModel model,
      InjectionScanner scanner,
      SensitiveDataRedactor redactor,
      KeyedHasher hasher,
      RagProperties properties) {
    this.model = model;
    this.scanner = scanner;
    this.redactor = redactor;
    this.hasher = hasher;
    this.settings = properties.embedding();
  }

  @Override
  public ScreenedQuestion screen(String question) {
    String visible = question == null ? "" : INVISIBLE.matcher(question).replaceAll("");
    if (visible.isBlank()) {
      throw new InvalidQueryException(InvalidQueryException.Reason.BLANK);
    }
    if (encoding.countTokensOrdinary(question) > MAX_TOKENS) {
      throw new InvalidQueryException(InvalidQueryException.Reason.TOO_LONG);
    }
    refuseInjection(question);
    RedactionResult redaction = redactor.redact(visible);
    return new ScreenedQuestion(redaction.text(), redaction.counts());
  }

  @Override
  public float[] embed(ScreenedQuestion question) {
    EmbeddingResponse response =
        callWithRetries(
            new EmbeddingRequest(List.of(question.text()), VoyageEmbeddingOptions.query()));
    if (response.getResults().size() != 1
        || response.getResults().get(0).getOutput().length != settings.dimensions()) {
      throw new VoyageEmbeddingException(
          "Voyage did not return one vector of " + settings.dimensions() + " dimensions");
    }
    return response.getResults().get(0).getOutput();
  }

  // The text as written, its compatibility form and whatever is hidden in base64 are all matched.
  private void refuseInjection(String question) {
    List<String> forms = new ArrayList<>();
    forms.add(question);
    forms.add(Normalizer.normalize(question, Normalizer.Form.NFKC));
    Matcher runs = BASE64_RUN.matcher(question);
    while (runs.find()) {
      decode(runs.group(), forms);
    }
    Set<String> categories = new TreeSet<>();
    for (String form : forms) {
      ScanResult scan = scanner.scan(form);
      categories.addAll(scan.categories());
    }
    if (!categories.isEmpty()) {
      SECURITY.warn(
          "event=query_rejected rule=RAG-20 queryHash={} categories={}",
          hasher.hash(question),
          categories);
      throw new InjectionDetectedException();
    }
  }

  private static void decode(String run, List<String> into) {
    try {
      into.add(new String(Base64.getDecoder().decode(run), StandardCharsets.UTF_8));
    } catch (IllegalArgumentException notBase64) {
      // An ordinary long word, already scanned as written.
    }
  }

  private EmbeddingResponse callWithRetries(EmbeddingRequest request) {
    int retry = 0;
    while (true) {
      try {
        return model.call(request);
      } catch (VoyageEmbeddingException failure) {
        if (!failure.isRetryable() || retry >= settings.retry().maxAttempts()) {
          throw failure;
        }
        retry++;
        LOG.warn("Query embedding failed, retry attempt {}", retry);
        pause(settings.retry().initialBackoff().multipliedBy(1L << (retry - 1)));
      }
    }
  }

  private static void pause(Duration delay) {
    try {
      Thread.sleep(delay);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new VoyageEmbeddingException("Interrupted while waiting to retry");
    }
  }
}
