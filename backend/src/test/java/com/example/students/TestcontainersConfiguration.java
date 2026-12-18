package com.example.students;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.MSSQLServerContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

  static final String SQL_SERVER_IMAGE = "mcr.microsoft.com/mssql/server:2022-latest";

  @Bean
  @ServiceConnection
  MSSQLServerContainer sqlServerContainer() {
    return new MSSQLServerContainer(SQL_SERVER_IMAGE).acceptLicense();
  }
}
