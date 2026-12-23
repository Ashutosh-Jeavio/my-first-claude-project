package com.capstone.rag.evaluation;

import com.capstone.rag.config.EvaluationProperties;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Loads both corpora for the evaluation sidecar, asking nothing. */
@Component
@Profile("eval")
class CorpusIngestRunner implements ApplicationRunner {

  private static final List<Path> CORPORA =
      List.of(Path.of("eval", "corpus"), Path.of("eval", "corpus-long"));
  private static final Logger LOG = LoggerFactory.getLogger(CorpusIngestRunner.class);

  private final CorpusLoader loader;
  private final EvaluationProperties evaluation;

  CorpusIngestRunner(CorpusLoader loader, EvaluationProperties evaluation) {
    this.loader = loader;
    this.evaluation = evaluation;
  }

  @Override
  public void run(ApplicationArguments arguments) throws IOException {
    if (evaluation.mode() != EvaluationProperties.Mode.INGEST_ONLY) {
      return;
    }
    loader.load(CORPORA);
    LOG.info("Evaluation documents loaded");
  }
}
