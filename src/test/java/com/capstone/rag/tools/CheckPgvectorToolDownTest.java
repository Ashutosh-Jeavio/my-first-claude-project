package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class CheckPgvectorToolDownTest {

  @Test
  void unreachableDatabaseIsReportedDown() {
    CheckPgvectorTool tool =
        new CheckPgvectorTool(
            new JdbcTemplate(new DriverManagerDataSource("jdbc:postgresql://localhost:1/none")));

    ToolResult result = tool.run(new DefaultApplicationArguments());

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.body()).containsEntry("status", "DOWN");
    assertThat((String) result.body().get("error")).isNotBlank();
  }
}
