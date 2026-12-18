package com.example.students.config;

import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

  /** A number or boolean sent where text is expected is a client error, not silently text. */
  @Bean
  JsonMapperBuilderCustomizer strictTextCoercion() {
    return builder ->
        builder.withCoercionConfig(
            LogicalType.Textual,
            config ->
                config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
  }

  /** The endpoint is public: cap what one request can make the parser hold in memory. */
  @Bean
  JsonFactoryBuilderCustomizer streamReadLimits() {
    return builder ->
        builder.streamReadConstraints(
            StreamReadConstraints.builder()
                .maxStringLength(1_000)
                .maxDocumentLength(16_384)
                .build());
  }
}
