package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;

@IntegrationTest
class EmbeddingModelInfoToolIT {

  @Autowired private EmbeddingModelInfoTool tool;
  @Autowired private ObjectMapper objectMapper;

  @Test
  void reportsTheConfiguredModelAndTheTableDimension() throws Exception {
    ToolResult result = tool.run(new DefaultApplicationArguments());

    assertThat(result.exitCode()).isZero();
    String json = objectMapper.writeValueAsString(result.body());
    assertThat(json)
        .isEqualTo(
            "{\"provider\":\"voyage-ai\",\"model\":\"voyage-3.5\",\"dimensions\":1024,"
                + "\"tableDimensions\":1024,\"apiKeyConfigured\":true}")
        .doesNotContain("test-voyage-key");
  }
}
