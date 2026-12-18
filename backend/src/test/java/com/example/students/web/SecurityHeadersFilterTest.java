package com.example.students.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersFilterTest {

  @Test
  void setsTheFourSecurityHeaders() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    new SecurityHeadersFilter()
        .doFilter(new MockHttpServletRequest(), response, new MockFilterChain());

    assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
  }
}
