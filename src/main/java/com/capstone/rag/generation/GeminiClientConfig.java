package com.capstone.rag.generation;

import com.capstone.rag.config.GenerationProperties;
import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The client Spring AI calls Gemini with, replacing its auto-configured one so that a timeout
 * applies: the SDK has none by default. The application never calls the client itself.
 */
@Configuration(proxyBeanMethods = false)
class GeminiClientConfig {

  @Bean
  Client googleGenAiClient(
      @Value("${spring.ai.google.genai.api-key}") String apiKey, GenerationProperties properties) {
    return Client.builder().apiKey(apiKey).httpOptions(httpOptions(properties.timeout())).build();
  }

  // The SDK retries 5 times by itself; one attempt leaves the bounded retry to Spring AI.
  static HttpOptions httpOptions(Duration timeout) {
    return HttpOptions.builder()
        .timeout(Math.toIntExact(timeout.toMillis()))
        .retryOptions(HttpRetryOptions.builder().attempts(1).build())
        .build();
  }
}
