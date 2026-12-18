package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.students.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class StudentCreateIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;

  private static String body(String email) {
    return """
    {"firstName":"Test","lastName":"Student","email":"%s","phoneNumber":"+1 555 0100",
     "dateOfBirth":"2004-05-17","gender":"FEMALE","course":"COMPUTER_SCIENCE",
     "enrollmentDate":"2027-01-10"}\
    """
        .formatted(email);
  }

  private int send(String json) throws Exception {
    return mockMvc
        .perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(json))
        .andReturn()
        .getResponse()
        .getStatus();
  }

  private int rowsWithEmail(String normalisedEmail) {
    Integer count =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM students WHERE email = ?", Integer.class, normalisedEmail);
    return count == null ? 0 : count;
  }

  @Test
  void postCreatesRowWithGeneratedId() throws Exception {
    mockMvc
        .perform(
            post("/api/students")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("create@example.com")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.id").isNumber())
        .andExpect(jsonPath("$.data.email").value("create@example.com"));

    assertThat(rowsWithEmail("create@example.com")).isEqualTo(1);
  }

  @Test
  void sameEmailInDifferentCaseReturns409() throws Exception {
    assertThat(send(body("case@example.com"))).isEqualTo(201);

    mockMvc
        .perform(
            post("/api/students")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("CASE@Example.com")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_EXISTS"))
        .andExpect(jsonPath("$.error.details[0].field").value("email"));

    assertThat(rowsWithEmail("case@example.com")).isEqualTo(1);
  }

  @Test
  void paddedMixedCaseEmailIsStoredNormalised() throws Exception {
    assertThat(send(body("  Padded.Mixed@Example.COM "))).isEqualTo(201);

    assertThat(rowsWithEmail("padded.mixed@example.com")).isEqualTo(1);
  }

  @Test
  void concurrentDuplicatePostsGiveOneCreatedAndOneConflict() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    Callable<Integer> request =
        () -> {
          start.await();
          return send(body("race@example.com"));
        };
    List<Future<Integer>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      results.add(executor.submit(request));
      results.add(executor.submit(request));
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> result : results) {
        statuses.add(result.get());
      }
      assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    }
    assertThat(rowsWithEmail("race@example.com")).isEqualTo(1);
  }
}
