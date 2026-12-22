package com.capstone.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class OutcomeRecorderTest {

  private final OutcomeRecorder recorder = new OutcomeRecorder(mock(IngestionAuditLog.class));

  @Test
  void aConnectorIdCannotForgeLogLines(CapturedOutput output) {
    String connectorId = "x\r\nFORGED \u001B[31m\u2028\u2029end";
    recorder.record(
        new AuditEntry(
            connectorId, "a1", null, Decision.REJECTED, "CONNECTOR_NOT_ALLOWED", Map.of(), 0, 0));
    assertThat(output).contains("connector=x__FORGED _[31m__end");
  }
}
