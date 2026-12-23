package com.capstone.rag.evaluation;

import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.ingestion.Decision;
import com.capstone.rag.ingestion.DocumentOutcome;
import com.capstone.rag.ingestion.IngestionService;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Renders corpus folders into the evaluation connector's root and ingests them. */
@Component
@Profile("eval")
class CorpusLoader {

  private static final String CONNECTOR = "eval";

  private final IngestionService ingestion;
  private final IngestionProperties ingestionProperties;

  CorpusLoader(IngestionService ingestion, IngestionProperties ingestionProperties) {
    this.ingestion = ingestion;
    this.ingestionProperties = ingestionProperties;
  }

  /** Returns the connector's root. Fails on a document that isn't accepted. */
  Path load(List<Path> corpora) throws IOException {
    Path root =
        Path.of(
                ingestionProperties
                    .connector(CONNECTOR)
                    .orElseThrow(
                        () -> new IllegalStateException("The eval connector is not configured"))
                    .root())
            .toAbsolutePath();
    List<Path> files = new ArrayList<>();
    for (Path corpus : corpora) {
      files.addAll(new CorpusRenderer().render(corpus, root));
    }
    ingest(files);
    return root;
  }

  private void ingest(List<Path> files) {
    List<DocumentSource> sources =
        files.stream().map(f -> new DocumentSource(CONNECTOR, f.toUri(), null)).toList();
    for (DocumentOutcome outcome : ingestion.ingest(sources).outcomes()) {
      if (outcome.decision() != Decision.ACCEPTED) {
        throw new IllegalStateException(
            "A corpus document was not ingested: "
                + outcome.decision()
                + " "
                + outcome.reasonCode());
      }
    }
  }
}
