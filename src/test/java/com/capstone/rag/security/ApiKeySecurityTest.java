package com.capstone.rag.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capstone.rag.config.AuditProperties;
import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.KeyedHasher;
import com.capstone.rag.config.SecurityProperties;
import com.capstone.rag.config.WebProperties;
import com.capstone.rag.support.TestCallers;
import com.capstone.rag.web.CorsConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
    controllers = ApiKeySecurityTest.Probe.class,
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
    properties = "rag.audit.hmac-key=test-audit-key-0123456789-0123456789")
@Import({ApiKeySecurityTest.Probe.class, SecurityConfig.class, CorsConfig.class, KeyedHasher.class})
@EnableConfigurationProperties({
  SecurityProperties.class,
  AuditProperties.class,
  WebProperties.class
})
class ApiKeySecurityTest {

  @RestController
  static class Probe {

    @GetMapping("/probe")
    String probe(@AuthenticationPrincipal CallerIdentity caller) {
      return caller.callerId();
    }

    @PostMapping("/api/query")
    String query() {
      return "ok";
    }
  }

  @Autowired private MockMvc mvc;

  @DynamicPropertySource
  static void callers(DynamicPropertyRegistry registry) {
    TestCallers.register(registry);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "Bearer",
        "Bearer ",
        "Basic dGVzdDp0ZXN0",
        "test-key-0000000000000000000000000000000",
        "Bearer test-key-0000000000000000000000000000001",
        "Bearer short"
      })
  void anythingButAKnownKeyIs401InTheEnvelope(String authorization) throws Exception {
    MockHttpServletRequestBuilder request = get("/probe");
    if (authorization != null) {
      request.header("Authorization", authorization);
    }
    mvc.perform(request)
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"))
        .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.meta.requestId").isNotEmpty());
  }

  @Test
  void aKnownKeyResolvesItsCallerAndSendsSecurityHeaders() throws Exception {
    mvc.perform(get("/probe").header("Authorization", "Bearer " + TestCallers.KEY))
        .andExpect(status().isOk())
        .andExpect(content().string("test-caller"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(header().exists("Content-Security-Policy"))
        .andExpect(header().exists("Permissions-Policy"));
  }

  @Test
  void aKeyInTheQueryStringIsNotAccepted() throws Exception {
    mvc.perform(get("/probe").param("access_token", TestCallers.KEY))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void noRouteIsPublic() throws Exception {
    mvc.perform(get("/anything-else")).andExpect(status().isUnauthorized());
  }

  @Test
  void unlistedOriginsGetNoCorsHeaders() throws Exception {
    mvc.perform(
            options("/api/query")
                .header("Origin", "https://evil.example.com")
                .header("Access-Control-Request-Method", "POST"))
        .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
  }

  @Test
  void failuresAreLoggedToTheSecurityLoggerWithoutTheKey() throws Exception {
    Logger security = (Logger) LoggerFactory.getLogger("SECURITY");
    ListAppender<ILoggingEvent> events = new ListAppender<>();
    events.start();
    security.addAppender(events);
    try {
      mvc.perform(
          get("/probe").header("Authorization", "Bearer test-key-0000000000000000000000000000001"));
    } finally {
      security.detachAppender(events);
    }
    assertThat(events.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .anySatisfy(line -> assertThat(line).contains("event=authentication_failed"))
        .noneSatisfy(line -> assertThat(line).contains("test-key-"));
  }
}
