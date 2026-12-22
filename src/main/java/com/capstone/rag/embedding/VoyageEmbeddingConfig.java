package com.capstone.rag.embedding;

import com.capstone.rag.config.RagProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Wires the Voyage adapter as the application's embedding model. */
@Configuration(proxyBeanMethods = false)
class VoyageEmbeddingConfig {

  @Bean
  VoyageEmbeddingModel voyageEmbeddingModel(
      RestClient.Builder builder, RagProperties properties, VoyageProperties voyage) {
    ClientHttpRequestFactorySettings timeouts =
        ClientHttpRequestFactorySettings.defaults()
            .withConnectTimeout(voyage.connectTimeout())
            .withReadTimeout(voyage.readTimeout());
    RestClient restClient =
        builder
            .baseUrl(voyage.baseUrl())
            .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(timeouts))
            .build();
    return new VoyageEmbeddingModel(restClient, properties, voyage);
  }
}
