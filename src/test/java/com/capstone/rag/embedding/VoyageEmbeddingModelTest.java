package com.capstone.rag.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withRawStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.capstone.rag.config.RagProperties;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class VoyageEmbeddingModelTest {

  private static final String URL = "https://voyage.test/v1/embeddings";
  private static final int DIMENSIONS = 1024;

  private final RestClient.Builder builder = RestClient.builder().baseUrl("https://voyage.test/v1");
  private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
  private final VoyageEmbeddingModel model =
      new VoyageEmbeddingModel(
          builder.build(),
          new RagProperties(
              new RagProperties.Chunking(512, 50),
              new RagProperties.Embedding(
                  "voyage-ai",
                  "voyage-3.5",
                  DIMENSIONS,
                  new RagProperties.Batch(128, 100_000),
                  new RagProperties.Retry(3, Duration.ofSeconds(1)))),
          new VoyageProperties(
              "https://voyage.test/v1",
              "test-voyage-key",
              Duration.ofSeconds(5),
              Duration.ofSeconds(30)));

  @Test
  void sendsDocumentRequestWithBearerHeader() {
    server
        .expect(requestTo(URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("Authorization", "Bearer test-voyage-key"))
        .andExpect(
            content()
                .json(
                    """
                    {"input":["a","b"],"model":"voyage-3.5","input_type":"document",
                     "output_dimension":1024}
                    """,
                    true))
        .andRespond(json(response(item(0, vector(1)), item(1, vector(2)))));

    assertThat(call("a", "b").getResults()).hasSize(2);
    server.verify();
  }

  // The API rejects unknown fields, which must not break reading Voyage's richer responses.
  @Test
  void extraResponseFieldsAreIgnoredByAStrictMapper() {
    RestClient.Builder strict =
        RestClient.builder()
            .baseUrl("https://voyage.test/v1")
            .messageConverters(converters -> {
              converters.clear();
              converters.add(
                  new MappingJackson2HttpMessageConverter(
                      Jackson2ObjectMapperBuilder.json().failOnUnknownProperties(true).build()));
            });
    MockRestServiceServer strictServer = MockRestServiceServer.bindTo(strict).build();
    VoyageEmbeddingModel strictModel =
        new VoyageEmbeddingModel(
            strict.build(),
            new RagProperties(
                new RagProperties.Chunking(512, 50),
                new RagProperties.Embedding(
                    "voyage-ai",
                    "voyage-3.5",
                    DIMENSIONS,
                    new RagProperties.Batch(128, 100_000),
                    new RagProperties.Retry(3, Duration.ofSeconds(1)))),
            new VoyageProperties(
                "https://voyage.test/v1",
                "test-voyage-key",
                Duration.ofSeconds(5),
                Duration.ofSeconds(30)));
    String vector = Arrays.toString(new float[DIMENSIONS]);
    strictServer
        .expect(requestTo(URL))
        .andRespond(
            json(
                "{\"object\":\"list\",\"model\":\"voyage-3.5\",\"data\":"
                    + "[{\"object\":\"embedding\",\"index\":0,\"embedding\":"
                    + vector
                    + "}],\"usage\":{\"total_tokens\":1,\"text_tokens\":1}}"));

    assertThat(strictModel.embed(List.of("a"))).hasSize(1);
  }

  @Test
  void queryOptionsSendQueryInputType() {
    server
        .expect(requestTo(URL))
        .andExpect(content().json("{\"input_type\":\"query\"}"))
        .andRespond(json(response(item(0, vector(1)))));

    model.call(new EmbeddingRequest(List.of("a"), VoyageEmbeddingOptions.query()));

    server.verify();
  }

  @Test
  void mapsEmbeddingsInIndexOrder() {
    server
        .expect(requestTo(URL))
        .andRespond(json(response(item(1, vector(2)), item(0, vector(1)))));

    List<Embedding> results = call("a", "b").getResults();

    assertThat(results.get(0).getOutput()[0]).isEqualTo(1f);
    assertThat(results.get(1).getOutput()[0]).isEqualTo(2f);
    assertThat(results).extracting(Embedding::getIndex).containsExactly(0, 1);
  }

  @Test
  void copiesUsageTotalTokensIntoMetadata() {
    server.expect(requestTo(URL)).andRespond(json(response(item(0, vector(1)))));

    assertThat(call("a").getMetadata().getUsage().getTotalTokens()).isEqualTo(7);
  }

  @Test
  void non2xxThrowsWithoutKeyOrBody() {
    server.expect(requestTo(URL)).andRespond(withServerError().body("boom-body"));

    assertThatThrownBy(() -> call("a"))
        .isInstanceOf(VoyageEmbeddingException.class)
        .hasMessageContaining("500")
        .hasMessageNotContaining("test-voyage-key")
        .hasMessageNotContaining("boom-body")
        .hasNoCause();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "not json",
        "{}",
        "{\"data\":null}",
        "{\"data\":[null]}",
        "{\"data\":[{\"index\":0}]}"
      })
  void malformedBodyThrows(String body) {
    server.expect(requestTo(URL)).andRespond(json(body));

    assertThatThrownBy(() -> call("a")).isInstanceOf(VoyageEmbeddingException.class);
  }

  @Test
  void wrongEmbeddingCountThrows() {
    server.expect(requestTo(URL)).andRespond(json(response(item(0, vector(1)))));

    assertThatThrownBy(() -> call("a", "b")).isInstanceOf(VoyageEmbeddingException.class);
  }

  @Test
  void duplicateIndexThrows() {
    server
        .expect(requestTo(URL))
        .andRespond(json(response(item(0, vector(1)), item(0, vector(2)))));

    assertThatThrownBy(() -> call("a", "b")).isInstanceOf(VoyageEmbeddingException.class);
  }

  @Test
  void wrongVectorSizeThrows() {
    server.expect(requestTo(URL)).andRespond(json(response(item(0, new float[3]))));

    assertThatThrownBy(() -> call("a")).isInstanceOf(VoyageEmbeddingException.class);
  }

  @Test
  void timeoutThrows() {
    SocketTimeoutException timeout = new SocketTimeoutException("read timed out");
    server.expect(requestTo(URL)).andRespond(withException(timeout));

    assertThatThrownBy(() -> call("a"))
        .isInstanceOf(VoyageEmbeddingException.class)
        .hasCause(timeout);
  }

  @ParameterizedTest
  @ValueSource(ints = {429, 500, 503})
  void rateLimitsAndServerErrorsAreRetryable(int status) {
    server.expect(requestTo(URL)).andRespond(withRawStatus(status));

    assertThat(failureOf("a").isRetryable()).isTrue();
  }

  @Test
  void aTimeoutIsRetryable() {
    server.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("t")));

    assertThat(failureOf("a").isRetryable()).isTrue();
  }

  @Test
  void aClientErrorIsNotRetryable() {
    server.expect(requestTo(URL)).andRespond(withRawStatus(400));

    assertThat(failureOf("a").isRetryable()).isFalse();
  }

  @Test
  void aWrongVectorCountIsNotRetryable() {
    server.expect(requestTo(URL)).andRespond(json(response(item(0, vector(1)))));

    assertThat(failureOf("a", "b").isRetryable()).isFalse();
  }

  private VoyageEmbeddingException failureOf(String... inputs) {
    return org.assertj.core.api.Assertions.catchThrowableOfType(
        VoyageEmbeddingException.class, () -> call(inputs));
  }

  @Test
  void emptyInputMakesNoHttpCall() {
    assertThat(call().getResults()).isEmpty();
    server.verify();
  }

  @Test
  void dimensionsReturnsTheConfiguredValue() {
    assertThat(model.dimensions()).isEqualTo(DIMENSIONS);
    server.verify();
  }

  private EmbeddingResponse call(String... inputs) {
    return model.call(new EmbeddingRequest(List.of(inputs), null));
  }

  private static org.springframework.test.web.client.ResponseCreator json(String body) {
    return withSuccess(body, MediaType.APPLICATION_JSON);
  }

  private static String response(String... items) {
    return "{\"data\":[%s],\"usage\":{\"total_tokens\":7}}".formatted(String.join(",", items));
  }

  private static String item(int index, float[] vector) {
    return "{\"index\":%d,\"embedding\":%s}".formatted(index, Arrays.toString(vector));
  }

  private static float[] vector(float first) {
    float[] vector = new float[DIMENSIONS];
    vector[0] = first;
    return vector;
  }
}
