package com.example.students.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

class ApplicationConfigTest {

  private static Properties load() {
    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ClassPathResource("application.yml"));
    return yaml.getObject();
  }

  @Test
  void flywayUsesItsOwnMigrationCredentialsWithNoDefaults() {
    Properties config = load();

    assertThat(config.getProperty("spring.flyway.user")).isEqualTo("${DB_MIGRATION_USERNAME}");
    assertThat(config.getProperty("spring.flyway.password")).isEqualTo("${DB_MIGRATION_PASSWORD}");
    assertThat(config.getProperty("spring.datasource.username")).isEqualTo("${DB_USERNAME}");
  }
}
