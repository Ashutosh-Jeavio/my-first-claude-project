package com.example.students.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.students.config.JacksonConfig;
import com.example.students.web.RequestIdFilter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(ProbeController.class)
@Import({GlobalExceptionHandler.class, RequestIdFilter.class, JacksonConfig.class})
class GlobalExceptionHandlerTest {

  @Autowired private MockMvc mockMvc;

  private ResultActions postJson(String body) throws Exception {
    return mockMvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions assertEnvelope(ResultActions actions, int status, String code)
      throws Exception {
    String requestId = actions.andReturn().getResponse().getHeader("X-Request-Id");
    return actions
        .andExpect(status().is(status))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.error.code").value(code))
        .andExpect(jsonPath("$.meta.requestId").value(requestId))
        .andExpect(header().exists("X-Request-Id"));
  }

  @Test
  void validationFailureGives400WithFieldDetail() throws Exception {
    assertEnvelope(postJson("{\"name\":\"  \",\"when\":\"2026-01-01\"}"), 400, "VALIDATION_ERROR")
        .andExpect(jsonPath("$.error.details[0].field").value("name"))
        .andExpect(jsonPath("$.error.details[0].issue").value("Name is required"));
  }

  @Test
  void unknownPropertyGives400NamingTheProperty() throws Exception {
    assertEnvelope(
            postJson("{\"name\":\"a\",\"when\":\"2026-01-01\",\"nickname\":\"x\"}"),
            400,
            "VALIDATION_ERROR")
        .andExpect(jsonPath("$.error.details[0].field").value("nickname"))
        .andExpect(jsonPath("$.error.details[0].issue").value("Unknown field"));
  }

  @Test
  void invalidDateValueGives400OnThatField() throws Exception {
    assertEnvelope(postJson("{\"name\":\"a\",\"when\":\"2026-02-30\"}"), 400, "VALIDATION_ERROR")
        .andExpect(jsonPath("$.error.details[0].field").value("when"))
        .andExpect(jsonPath("$.error.details[0].issue").value("Invalid value"));
  }

  @Test
  void scalarOfTheWrongTypeGives400OnThatField() throws Exception {
    assertEnvelope(postJson("{\"name\":123,\"when\":\"2026-01-01\"}"), 400, "VALIDATION_ERROR")
        .andExpect(jsonPath("$.error.details[0].field").value("name"));
  }

  @Test
  void unreadableEmptyNullAndArrayBodiesGive400WithNoDetails() throws Exception {
    for (String body : new String[] {"{not json", "", "null", "[]"}) {
      assertEnvelope(postJson(body), 400, "VALIDATION_ERROR")
          .andExpect(jsonPath("$.error.details").isEmpty());
    }
  }

  @Test
  void unknownRouteGives404() throws Exception {
    assertEnvelope(mockMvc.perform(get("/nope")), 404, "NOT_FOUND")
        .andExpect(jsonPath("$.error.details").isEmpty());
  }

  @Test
  void wrongMethodGives405() throws Exception {
    assertEnvelope(mockMvc.perform(get("/probe")), 405, "METHOD_NOT_ALLOWED");
  }

  @Test
  void nonJsonContentTypeGives415() throws Exception {
    assertEnvelope(
        mockMvc.perform(post("/probe").contentType(MediaType.TEXT_PLAIN).content("hello")),
        415,
        "UNSUPPORTED_MEDIA_TYPE");
  }

  @Test
  void conflictErrorGives409WithItsCode() throws Exception {
    assertEnvelope(mockMvc.perform(get("/probe/conflict")), 409, "SOME_CONFLICT")
        .andExpect(jsonPath("$.error.details[0].field").value("thing"));
  }

  @Test
  void uniqueEmailViolationGives409() throws Exception {
    assertEnvelope(mockMvc.perform(get("/probe/integrity")), 409, "EMAIL_ALREADY_EXISTS")
        .andExpect(jsonPath("$.error.details[0].field").value("email"))
        .andExpect(
            jsonPath("$.error.details[0].issue").value("A student with this email already exists"));
  }

  @Test
  void otherIntegrityViolationGives500() throws Exception {
    assertEnvelope(mockMvc.perform(get("/probe/other-integrity")), 500, "INTERNAL_ERROR");
  }

  @Test
  void unexpectedExceptionGives500WithoutLeakingDetails() throws Exception {
    assertEnvelope(mockMvc.perform(get("/probe/boom")), 500, "INTERNAL_ERROR")
        .andExpect(content().string(not(containsString("secret internal detail"))))
        .andExpect(content().string(not(containsString("IllegalStateException"))))
        .andExpect(content().string(not(containsString("at com.example"))));
  }

  @Test
  void oversizedTextValueIsRejectedWhileParsingWith400() throws Exception {
    assertEnvelope(
            postJson("{\"name\":\"" + "a".repeat(5_000) + "\",\"when\":\"2026-01-01\"}"),
            400,
            "VALIDATION_ERROR")
        .andExpect(jsonPath("$.error.details[0].field").value("name"));
  }

  @Test
  void frameworkRaised5xxIsLoggedWithItsCause() throws Exception {
    Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      assertEnvelope(mockMvc.perform(get("/probe/framework-5xx")), 503, "INTERNAL_ERROR");
    } finally {
      logger.detachAppender(appender);
    }
    assertThat(appender.list)
        .anyMatch(event ->
            event.getLevel() == Level.ERROR
                && event.getThrowableProxy() != null
                && event.getThrowableProxy().getCause() != null
                && event.getThrowableProxy().getCause().getMessage().contains("probe outage"));
  }

  @Test
  void incomingWellFormedRequestIdIsEchoedInTheErrorMeta() throws Exception {
    String id = UUID.randomUUID().toString();
    mockMvc
        .perform(get("/nope").header("X-Request-Id", id))
        .andExpect(header().string("X-Request-Id", id))
        .andExpect(jsonPath("$.meta.requestId").value(id));
  }
}
