package com.capstone.rag.embedding;

import com.capstone.rag.config.RagProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Spring AI {@link EmbeddingModel} over Voyage AI's REST API. */
public class VoyageEmbeddingModel implements EmbeddingModel {

  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERROR = 500;

  private final RestClient restClient;
  private final String model;
  private final int dimensions;
  private final String apiKey;

  public VoyageEmbeddingModel(
      RestClient restClient, RagProperties properties, VoyageProperties voyage) {
    this.restClient = restClient;
    this.model = properties.embedding().model();
    this.dimensions = properties.embedding().dimensions();
    this.apiKey = voyage.apiKey();
  }

  @Override
  public EmbeddingResponse call(EmbeddingRequest request) {
    List<String> inputs = request.getInstructions();
    if (inputs.isEmpty()) {
      return new EmbeddingResponse(List.of());
    }
    VoyageResponse response =
        post(new VoyageRequest(inputs, model, inputType(request), dimensions));
    int totalTokens = response.usage() == null ? 0 : response.usage().totalTokens();
    return new EmbeddingResponse(
        toEmbeddings(response.data(), inputs.size()),
        new EmbeddingResponseMetadata(model, new DefaultUsage(totalTokens, 0, totalTokens)));
  }

  @Override
  public float[] embed(Document document) {
    return embed(document.getText());
  }

  @Override
  public int dimensions() {
    return dimensions;
  }

  private static String inputType(EmbeddingRequest request) {
    VoyageEmbeddingOptions.InputType type =
        request.getOptions() instanceof VoyageEmbeddingOptions options
            ? options.inputType()
            : VoyageEmbeddingOptions.InputType.DOCUMENT;
    return type.name().toLowerCase(Locale.ROOT);
  }

  private VoyageResponse post(VoyageRequest body) {
    try {
      VoyageResponse response =
          restClient
              .post()
              .uri("/embeddings")
              .headers(headers -> headers.setBearerAuth(apiKey))
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .retrieve()
              .body(VoyageResponse.class);
      if (response == null) {
        throw new VoyageEmbeddingException("Voyage returned an empty response");
      }
      return response;
    } catch (RestClientResponseException failure) {
      // The cause is left out: its message quotes the response body.
      int status = failure.getStatusCode().value();
      throw new VoyageEmbeddingException(
          "Voyage request failed with HTTP status " + status,
          null,
          status == TOO_MANY_REQUESTS || status >= SERVER_ERROR);
    } catch (ResourceAccessException failure) {
      Throwable cause = failure.getCause() instanceof IOException io ? io : null;
      throw new VoyageEmbeddingException("Voyage could not be reached or timed out", cause, true);
    } catch (RestClientException failure) {
      // The cause is left out: a parse error quotes the response body.
      throw new VoyageEmbeddingException("Voyage returned an unreadable response");
    }
  }

  private List<Embedding> toEmbeddings(List<VoyageEmbedding> data, int expected) {
    if (data == null || data.size() != expected) {
      throw new VoyageEmbeddingException(
          "Voyage returned the wrong number of embeddings, expected " + expected);
    }
    float[][] ordered = new float[expected][];
    for (VoyageEmbedding item : data) {
      if (item == null || item.index() < 0 || item.index() >= expected) {
        throw new VoyageEmbeddingException("Voyage returned an embedding with a bad index");
      }
      if (item.embedding() == null || item.embedding().length != dimensions) {
        throw new VoyageEmbeddingException(
            "Voyage returned a vector that does not have " + dimensions + " dimensions");
      }
      ordered[item.index()] = item.embedding();
    }
    // With the right count and in-range indexes, a gap can only come from a repeated index.
    return IntStream.range(0, expected)
        .mapToObj(index -> toEmbedding(ordered[index], index))
        .toList();
  }

  private static Embedding toEmbedding(float[] vector, int index) {
    if (vector == null) {
      throw new VoyageEmbeddingException("Voyage returned a repeated embedding index");
    }
    return new Embedding(vector, index);
  }

  private record VoyageRequest(
      List<String> input,
      String model,
      @JsonProperty("input_type") String inputType,
      @JsonProperty("output_dimension") int outputDimension) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record VoyageResponse(List<VoyageEmbedding> data, VoyageUsage usage) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record VoyageEmbedding(float[] embedding, int index) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record VoyageUsage(@JsonProperty("total_tokens") int totalTokens) {}
}
