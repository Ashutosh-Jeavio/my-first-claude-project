package com.example.students.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.students.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class NoPersonalDataInLogsTest {

  private static final String FIRST_NAME = "Zeldaqx";
  private static final String LAST_NAME = "Quibblesworthqx";
  private static final String EMAIL = "zeldaqx.q@example.com";
  private static final String PHONE = "+1 555 0147";

  @Autowired private MockMvc mockMvc;

  private static String body(String email, String phone) {
    return """
    {"firstName":"%s","lastName":"%s","email":"%s","phoneNumber":"%s",
     "dateOfBirth":"2004-05-17","gender":"OTHER","course":"COMPUTER_SCIENCE",
     "enrollmentDate":"2027-01-10"}\
    """
        .formatted(FIRST_NAME, LAST_NAME, email, phone);
  }

  private void send(String json) throws Exception {
    mockMvc.perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void createValidationFailureAndConflictLeaveNoPersonalDataInLogs(CapturedOutput output)
      throws Exception {
    send(body(EMAIL, PHONE));
    send(body("not-an-email-" + LAST_NAME, "999 888 7777"));
    send(body(EMAIL, PHONE));

    assertThat(output.getAll())
        .contains("Student created")
        .contains("studentId")
        .doesNotContain(FIRST_NAME)
        .doesNotContain(LAST_NAME)
        .doesNotContain(EMAIL)
        .doesNotContain(PHONE)
        .doesNotContain("999 888 7777");
  }
}
