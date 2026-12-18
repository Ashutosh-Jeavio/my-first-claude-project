package com.example.students.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** No security scheme: POST /api/students is public by design decision (see the design doc). */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

  @Bean
  OpenAPI studentsOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("Students API")
                .description("Add students. Every response uses the org envelope.")
                .version("v1"));
  }
}
