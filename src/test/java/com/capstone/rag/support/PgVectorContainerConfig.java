package com.capstone.rag.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class PgVectorContainerConfig {

  @Bean
  @ServiceConnection
  PostgreSQLContainer<?> pgVectorContainer() {
    return new PostgreSQLContainer<>(
        DockerImageName.parse("ankane/pgvector").asCompatibleSubstituteFor("postgres"));
  }
}
