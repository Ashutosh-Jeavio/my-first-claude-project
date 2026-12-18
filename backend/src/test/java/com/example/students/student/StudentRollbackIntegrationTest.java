package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.students.TestcontainersConfiguration;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "test.isolated-context=rollback")
class StudentRollbackIntegrationTest {

  @Autowired private DataSource dataSource;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void rollbackScriptDropsTheTable() {
    Integer before =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'students'",
            Integer.class);
    assertThat(before).isEqualTo(1);

    new ResourceDatabasePopulator(
            new ClassPathResource("db/rollback/V1__create_students_table_down.sql"))
        .execute(dataSource);

    Integer after =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME = 'students'",
            Integer.class);
    assertThat(after).isZero();
  }
}
