package com.example.students;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.MSSQLServerContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  static final String SQL_SERVER_IMAGE = "mcr.microsoft.com/mssql/server:2022-latest";

  @Bean
  @ServiceConnection
  MSSQLServerContainer sqlServerContainer() {
    return new MSSQLServerContainer(SQL_SERVER_IMAGE).acceptLicense();
  }

  /** Flyway has its own credentials in production; in tests it uses the container's. */
  @Bean
  DynamicPropertyRegistrar flywayCredentials(MSSQLServerContainer container) {
    return registry -> {
      registry.add("spring.flyway.user", container::getUsername);
      registry.add("spring.flyway.password", container::getPassword);
    };
  }
}
