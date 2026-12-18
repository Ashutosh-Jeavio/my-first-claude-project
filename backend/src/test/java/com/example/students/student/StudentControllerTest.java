package com.example.students.student;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.students.config.JacksonConfig;
import com.example.students.error.ConflictError;
import com.example.students.error.FieldIssue;
import com.example.students.error.GlobalExceptionHandler;
import com.example.students.student.StudentDto.CreateStudentRequest;
import com.example.students.student.StudentDto.StudentResponse;
import com.example.students.web.RequestIdFilter;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(StudentController.class)
@Import({GlobalExceptionHandler.class, RequestIdFilter.class, JacksonConfig.class})
class StudentControllerTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private JsonMapper jsonMapper;
  @MockitoBean private StudentService service;

  private static Map<String, Object> validBody() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("firstName", "Test");
    body.put("lastName", "Student");
    body.put("email", "test.student@example.com");
    body.put("phoneNumber", "+1 555 0100");
    body.put("dateOfBirth", "2004-05-17");
    body.put("gender", "FEMALE");
    body.put("course", "COMPUTER_SCIENCE");
    body.put("enrollmentDate", "2027-01-10");
    return body;
  }

  private ResultActions postRaw(String json) throws Exception {
    return mockMvc.perform(
        post("/api/students").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions postBody(Map<String, Object> body) throws Exception {
    return postRaw(jsonMapper.writeValueAsString(body));
  }

  private ResultActions postWith(String field, Object value) throws Exception {
    Map<String, Object> body = validBody();
    body.put(field, value);
    return postBody(body);
  }

  private static StudentResponse sampleResponse() {
    return new StudentResponse(
        12L,
        "Test",
        "Student",
        "test.student@example.com",
        "+1 555 0100",
        LocalDate.of(2004, 5, 17),
        Gender.FEMALE,
        Course.COMPUTER_SCIENCE,
        LocalDate.of(2027, 1, 10),
        OffsetDateTime.parse("2026-12-18T10:49:35Z"));
  }

  @Test
  void createReturns201WithEnvelopeAndRequestId() throws Exception {
    when(service.create(any())).thenReturn(sampleResponse());

    ResultActions result = postBody(validBody());

    String requestId = result.andReturn().getResponse().getHeader("X-Request-Id");
    result
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.id").value(12))
        .andExpect(jsonPath("$.data.email").value("test.student@example.com"))
        .andExpect(jsonPath("$.data.dateOfBirth").value("2004-05-17"))
        .andExpect(jsonPath("$.data.createdAt").exists())
        .andExpect(jsonPath("$.data", aMapWithSize(10)))
        .andExpect(jsonPath("$.meta.requestId").value(requestId));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "firstName",
        "lastName",
        "email",
        "phoneNumber",
        "dateOfBirth",
        "gender",
        "course",
        "enrollmentDate"
      })
  void eachMissingRequiredFieldReturns400WithThatField(String field) throws Exception {
    Map<String, Object> body = validBody();
    body.remove(field);

    postBody(body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.error.details[*].field").value(hasItem(field)));
    verify(service, never()).create(any());
  }

  @Test
  void missingFieldIssueUsesTheRequiredMessage() throws Exception {
    Map<String, Object> body = validBody();
    body.remove("firstName");
    body.remove("enrollmentDate");

    postBody(body)
        .andExpect(jsonPath("$.error.details[*].issue").value(hasItem("First name is required")))
        .andExpect(
            jsonPath("$.error.details[*].issue").value(hasItem("Enrollment date is required")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"firstName", "lastName"})
  void whitespaceOnlyNamesAreRejected(String field) throws Exception {
    postWith(field, "   ")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value(field));
  }

  @ParameterizedTest
  @ValueSource(strings = {"firstName", "lastName"})
  void nameLengthBoundary(String field) throws Exception {
    when(service.create(any())).thenReturn(sampleResponse());

    postWith(field, "a".repeat(100)).andExpect(status().isCreated());
    postWith(field, "a".repeat(101))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value(field))
        .andExpect(
            jsonPath("$.error.details[0].issue")
                .value(
                    (field.equals("firstName") ? "First name" : "Last name")
                        + " must be 1 to 100 characters"));
  }

  private static String emailOfLength(int length) {
    String local = "a".repeat(64);
    String suffix = ".com";
    String labels = "b".repeat(63) + "." + "c".repeat(63) + ".";
    int used = local.length() + 1 + labels.length() + suffix.length();
    return local + "@" + labels + "d".repeat(length - used) + suffix;
  }

  @Test
  void emailLengthBoundary() throws Exception {
    when(service.create(any())).thenReturn(sampleResponse());
    String at254 = emailOfLength(254);
    String at255 = emailOfLength(255);
    org.assertj.core.api.Assertions.assertThat(at254).hasSize(254);
    org.assertj.core.api.Assertions.assertThat(at255).hasSize(255);

    postWith("email", at254).andExpect(status().isCreated());
    postWith("email", at255)
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.error.details[*].issue")
                .value(hasItem("Email must be at most 254 characters")));
  }

  @Test
  void paddedEmailIsTrimmedBeforeValidation() throws Exception {
    when(service.create(any())).thenReturn(sampleResponse());

    postWith("email", "  a@example.com ").andExpect(status().isCreated());

    ArgumentCaptor<CreateStudentRequest> captor =
        ArgumentCaptor.forClass(CreateStudentRequest.class);
    verify(service).create(captor.capture());
    org.assertj.core.api.Assertions.assertThat(captor.getValue().email())
        .isEqualTo("a@example.com");
  }

  @ParameterizedTest
  @ValueSource(strings = {"not-an-email", "a@", "@example.com", "a b@example.com"})
  void malformedEmailReturns400(String email) throws Exception {
    postWith("email", email)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("email"))
        .andExpect(jsonPath("$.error.details[0].issue").value("Enter a valid email address"));
  }

  @Test
  void phoneFormatRules() throws Exception {
    when(service.create(any())).thenReturn(sampleResponse());

    postWith("phoneNumber", "+1 555 0100").andExpect(status().isCreated());
    for (String bad : new String[] {"abc", "123456", "1".repeat(21)}) {
      postWith("phoneNumber", bad)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.details[0].field").value("phoneNumber"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"dateOfBirth", "enrollmentDate"})
  void invalidDatesReturn400OnThatField(String field) throws Exception {
    for (String bad : new String[] {"2026-02-30", "17/05/2004", ""}) {
      postWith(field, bad)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.details[0].field").value(field));
    }
  }

  @Test
  void invalidEnumsReturn400() throws Exception {
    postWith("gender", "X")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("gender"));
    postWith("course", "PHYSICS")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("course"));
  }

  @Test
  void unknownPropertyReturns400() throws Exception {
    postWith("nickname", "x")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("nickname"));
  }

  @Test
  void numberWhereTextIsExpectedReturns400() throws Exception {
    postWith("firstName", 123)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("firstName"));
  }

  @Test
  void emptyNullAndArrayBodiesReturn400() throws Exception {
    mockMvc
        .perform(post("/api/students").contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest());
    for (String body : new String[] {"null", "[]"}) {
      postRaw(body)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }
  }

  @Test
  void nonJsonContentTypeReturns415() throws Exception {
    mockMvc
        .perform(post("/api/students").contentType(MediaType.TEXT_PLAIN).content("hello"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
  }

  @Test
  void getReturns405() throws Exception {
    mockMvc
        .perform(get("/api/students"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"))
        .andExpect(header().exists("X-Request-Id"));
  }

  @Test
  void conflictFromServiceReturns409WithEmailDetail() throws Exception {
    when(service.create(any()))
        .thenThrow(
            new ConflictError(
                "EMAIL_ALREADY_EXISTS",
                "A student with this email already exists",
                List.of(new FieldIssue("email", "A student with this email already exists"))));

    postBody(validBody())
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error.code").value("EMAIL_ALREADY_EXISTS"))
        .andExpect(jsonPath("$.error.details[0].field").value("email"));
  }
}
