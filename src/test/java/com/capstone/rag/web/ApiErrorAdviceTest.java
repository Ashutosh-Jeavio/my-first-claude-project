package com.capstone.rag.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.capstone.rag.config.AuditProperties;
import com.capstone.rag.config.KeyedHasher;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@ExtendWith(OutputCaptureExtension.class)
class ApiErrorAdviceTest {

  private static final String UUID_SHAPE =
      "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

  record Body(@NotBlank String name) {}

  @RestController
  static class Probe {

    @PostMapping(path = "/probe", consumes = MediaType.APPLICATION_JSON_VALUE)
    ApiResponse<String> probe(@Valid @RequestBody Body body) {
      return ApiResponse.of("ok", List.of());
    }

    @GetMapping("/boom")
    String boom() {
      throw new IllegalStateException("internal detail");
    }

    @GetMapping("/db")
    String db() {
      throw new DataAccessResourceFailureException(
          "SQL [tenant_id == \"tenant-in-sql\"]", new IllegalStateException("row-in-cause"));
    }
  }

  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(new Probe())
          .setControllerAdvice(new ApiErrorAdvice())
          .addFilters(
              new RequestIdFilter(
                  new KeyedHasher(new AuditProperties("test-audit-key-0123456789-0123456789"))))
          .build();

  @Test
  void successAndErrorsCarryTheSameRequestIdInHeaderAndBody() throws Exception {
    for (String body : List.of("{\"name\":\"a\"}", "{\"name\":\"\"}")) {
      MvcResult result =
          mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content(body))
              .andExpect(jsonPath("$.meta.requestId").value(matchesPattern(UUID_SHAPE)))
              .andExpect(jsonPath("$.meta.notices").doesNotExist())
              .andReturn();
      String id = JsonPath.read(result.getResponse().getContentAsString(), "$.meta.requestId");
      assertThat(result.getResponse().getHeader("X-Request-Id")).isEqualTo(id);
    }
  }

  @Test
  void aBlankFieldIs400WithAFieldIssueAndNoRejectedValue() throws Exception {
    mvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"  \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.error.details[0].field").value("name"))
        .andExpect(jsonPath("$.error.details[0].rejectedValue").doesNotExist());
  }

  @Test
  void malformedJsonIs400AndNeitherEchoedNorLogged(CapturedOutput output) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/probe")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\": \"secret-words"))
            .andExpect(status().isBadRequest())
            .andReturn();
    assertThat(result.getResponse().getContentAsString()).doesNotContain("secret-words");
    assertThat(output.getAll()).doesNotContain("secret-words");
  }

  @Test
  void wrongMethodIs405AndWrongContentTypeIs415() throws Exception {
    mvc.perform(get("/probe"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    mvc.perform(post("/probe").contentType(MediaType.TEXT_PLAIN).content("name"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
  }

  @Test
  void anUnexpectedErrorIs500WithNoDetail() throws Exception {
    String body =
        mvc.perform(get("/boom"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(body).doesNotContain("internal detail").doesNotContain("Exception");
  }

  @Test
  void aDatabaseErrorIs500InternalError(CapturedOutput output) throws Exception {
    mvc.perform(get("/db"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"));
    // The message carries SQL with the filter values, so only the types and the stack are logged.
    assertThat(output.getAll())
        .contains("DataAccessResourceFailureException", "IllegalStateException", "Probe.db")
        .doesNotContain("tenant-in-sql", "row-in-cause");
  }

  @Test
  void anIncomingRequestIdHeaderIsIgnored() throws Exception {
    MvcResult result =
        mvc.perform(get("/boom").header("X-Request-Id", "chosen-by-caller")).andReturn();
    assertThat(result.getResponse().getHeader("X-Request-Id"))
        .matches(UUID_SHAPE)
        .isNotEqualTo("chosen-by-caller");
  }
}
