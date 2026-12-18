package com.example.students.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.students.TestcontainersConfiguration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

class OpenApiDocsTest {

  @Nested
  @SpringBootTest
  @AutoConfigureMockMvc
  @Import(TestcontainersConfiguration.class)
  @ActiveProfiles("local")
  class WithLocalProfile {

    @Autowired private MockMvc mockMvc;

    @Test
    void apiDocsDescribePostStudents() throws Exception {
      mockMvc
          .perform(get("/v3/api-docs"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.paths['/api/students'].post.responses['201']").exists())
          .andExpect(jsonPath("$.paths['/api/students'].post.responses['400']").exists())
          .andExpect(jsonPath("$.paths['/api/students'].post.responses['409']").exists());
    }

    @Test
    void swaggerUiIsReachable() throws Exception {
      mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
  }

  @Nested
  @SpringBootTest
  @AutoConfigureMockMvc
  @Import(TestcontainersConfiguration.class)
  class WithoutLocalProfile {

    @Autowired private MockMvc mockMvc;

    @Test
    void docsAreOffWithoutLocalProfile() throws Exception {
      mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
      mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }
  }
}
