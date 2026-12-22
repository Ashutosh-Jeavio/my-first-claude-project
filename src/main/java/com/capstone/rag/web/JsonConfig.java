package com.capstone.rag.web;

import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** A number or boolean sent where text is expected is refused, not converted (API-12). */
@Configuration(proxyBeanMethods = false)
public class JsonConfig {

  @Bean
  Jackson2ObjectMapperBuilderCustomizer strictText() {
    return builder ->
        builder.postConfigurer(mapper -> {
          var text = mapper.coercionConfigFor(LogicalType.Textual);
          text.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
          text.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
          text.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
        });
  }
}
