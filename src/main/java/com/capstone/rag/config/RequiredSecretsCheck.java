package com.capstone.rag.config;

import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Stops startup when a secret's environment variable is missing or blank. Property binding would
 * otherwise keep the unresolved {@code ${NAME}} text and use it as the secret.
 */
@Configuration(proxyBeanMethods = false)
class RequiredSecretsCheck {

  private static final List<String> REQUIRED_VARIABLES =
      List.of(
          "PGVECTOR_URL",
          "PGVECTOR_USER",
          "PGVECTOR_PASSWORD",
          "VOYAGE_API_KEY",
          "GEMINI_API_KEY",
          "RAG_AUDIT_HMAC_KEY");

  // A post-processor runs before any bean is created, lazy initialization included.
  @Bean
  static BeanFactoryPostProcessor requiredSecrets(Environment environment) {
    return beanFactory -> verify(environment);
  }

  static void verify(Environment environment) {
    List<String> missing =
        REQUIRED_VARIABLES.stream()
            .filter(name -> !StringUtils.hasText(environment.getProperty(name)))
            .toList();
    if (!missing.isEmpty()) {
      throw new IllegalStateException(
          "Set these environment variables before starting: " + String.join(", ", missing));
    }
  }
}
