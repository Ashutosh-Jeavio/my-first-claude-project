package com.capstone.rag.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.capstone.rag.config.AuditProperties;
import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.KeyedHasher;
import com.capstone.rag.config.SecurityProperties;
import com.capstone.rag.config.WebProperties;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import com.capstone.rag.generation.AnswerWithheldException;
import com.capstone.rag.generation.GenerationFailedException;
import com.capstone.rag.queryembedding.InjectionDetectedException;
import com.capstone.rag.queryembedding.InvalidQueryException;
import com.capstone.rag.retrieval.RateLimitExceededException;
import com.capstone.rag.security.SecurityConfig;
import com.capstone.rag.support.TestCallers;
import com.capstone.rag.web.CorsConfig;
import com.capstone.rag.web.JsonConfig;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(
    controllers = QueryController.class,
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
    properties = {
      "rag.audit.hmac-key=test-audit-key-0123456789-0123456789",
      "spring.jackson.deserialization.fail-on-unknown-properties=true"
    })
@Import({SecurityConfig.class, CorsConfig.class, JsonConfig.class, KeyedHasher.class})
@EnableConfigurationProperties({
  SecurityProperties.class,
  AuditProperties.class,
  WebProperties.class
})
class QueryControllerTest {

  @Autowired private MockMvc mvc;
  @MockitoBean private QueryService service;

  @DynamicPropertySource
  static void callers(DynamicPropertyRegistry registry) {
    TestCallers.register(registry);
  }

  @Test
  void aValidCallReturnsTheEnvelope() throws Exception {
    when(service.answer(eq("What is the policy?"), any(CallerIdentity.class)))
        .thenReturn(
            new QueryResult(
                new RAGResponse("Yes. [Sources: 1]", List.of(new Citation(1, "a.pdf", 2)), 7),
                List.of()));
    ResultActions result =
        send("{\"question\":\"What is the policy?\"}")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.answer").value("Yes. [Sources: 1]"))
            .andExpect(jsonPath("$.data.sources[0].number").value(1))
            .andExpect(jsonPath("$.data.sources[0].documentName").value("a.pdf"))
            .andExpect(jsonPath("$.data.sources[0].page").value(2))
            .andExpect(jsonPath("$.data.latencyMs").value(7))
            .andExpect(jsonPath("$.meta.notices").doesNotExist())
            .andExpect(header().exists("X-Request-Id"));
    String requestId = result.andReturn().getResponse().getHeader("X-Request-Id");
    result.andExpect(jsonPath("$.meta.requestId").value(requestId));
  }

  @Test
  void noKeyIs401() throws Exception {
    mvc.perform(
            post("/api/query")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"q\"}"))
        .andExpect(status().isUnauthorized());
    verifyNoInteractions(service);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"question\":\"q\",\"tenantId\":\"other\"}",
        "{\"question\":\"  \"}",
        "{}",
        "",
        "null",
        "[]",
        "{\"question\":null}",
        "{\"question\":5}",
        "{\"question\":true}",
        "{\"question\": \"unterminated"
      })
  void aBadBodyIs400(String body) throws Exception {
    send(body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    verifyNoInteractions(service);
  }

  @Test
  void aQuestionOver4000CharactersIs400() throws Exception {
    send("{\"question\":\"" + "a".repeat(4001) + "\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error.details[0].field").value("question"));
    verifyNoInteractions(service);
  }

  @Test
  void aNonJsonContentTypeIs415() throws Exception {
    mvc.perform(
            post("/api/query")
                .header("Authorization", "Bearer " + TestCallers.KEY)
                .contentType(MediaType.TEXT_PLAIN)
                .content("q"))
        .andExpect(status().isUnsupportedMediaType());
  }

  @Test
  void getIs405AndAnUnknownPathIs404() throws Exception {
    mvc.perform(get("/api/query").header("Authorization", "Bearer " + TestCallers.KEY))
        .andExpect(status().isMethodNotAllowed());
    mvc.perform(get("/api/other").header("Authorization", "Bearer " + TestCallers.KEY))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
  }

  static Stream<Arguments> errors() {
    return Stream.of(
        arguments(
            new InvalidQueryException(InvalidQueryException.Reason.TOO_LONG),
            400,
            "VALIDATION_ERROR"),
        arguments(new InjectionDetectedException(), 422, "QUERY_REJECTED"),
        arguments(new RateLimitExceededException(42), 429, "RATE_LIMITED"),
        arguments(new VoyageEmbeddingException("internal detail"), 502, "UPSTREAM_UNAVAILABLE"),
        arguments(new GenerationFailedException(), 502, "UPSTREAM_UNAVAILABLE"),
        arguments(
            new AnswerWithheldException(AnswerWithheldException.Reason.SECRET),
            502,
            "ANSWER_WITHHELD"),
        arguments(
            new DataAccessResourceFailureException("internal detail"), 500, "INTERNAL_ERROR"));
  }

  @ParameterizedTest
  @MethodSource("errors")
  void errorsMapToTheirCodes(RuntimeException failure, int status, String code) throws Exception {
    when(service.answer(any(), any())).thenThrow(failure);
    String body =
        send("{\"question\":\"q\"}")
            .andExpect(status().is(status))
            .andExpect(jsonPath("$.error.code").value(code))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(body).doesNotContain("internal detail", "Exception", "at com.");
  }

  @Test
  void aRateLimitSaysWhenToRetry() throws Exception {
    when(service.answer(any(), any())).thenThrow(new RateLimitExceededException(42));
    send("{\"question\":\"q\"}").andExpect(header().string("Retry-After", "42"));
  }

  private ResultActions send(String body) throws Exception {
    return mvc.perform(
        post("/api/query")
            .header("Authorization", "Bearer " + TestCallers.KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }
}
