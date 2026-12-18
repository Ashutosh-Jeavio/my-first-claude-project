package com.example.students.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

  private final RequestIdFilter filter = new RequestIdFilter();

  private String run(MockHttpServletRequest request, MockHttpServletResponse response)
      throws Exception {
    AtomicReference<String> seenInChain = new AtomicReference<>();
    MockFilterChain chain =
        new MockFilterChain() {
          @Override
          public void doFilter(
              jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
            seenInChain.set(MDC.get(RequestIdFilter.MDC_KEY));
          }
        };
    filter.doFilter(request, response, chain);
    return seenInChain.get();
  }

  @Test
  void generatesUuidWhenAbsent() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    String seen = run(new MockHttpServletRequest(), response);

    String header = response.getHeader(RequestIdFilter.HEADER);
    assertThat(UUID.fromString(header)).isNotNull();
    assertThat(seen).isEqualTo(header);
  }

  @Test
  void reusesWellFormedIncomingId() throws Exception {
    String incoming = UUID.randomUUID().toString();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(RequestIdFilter.HEADER, incoming);
    MockHttpServletResponse response = new MockHttpServletResponse();

    String seen = run(request, response);

    assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(incoming);
    assertThat(seen).isEqualTo(incoming);
  }

  @Test
  void replacesMalformedIncomingId() throws Exception {
    String malformed = "abc\r\nX-Evil: 1";
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(RequestIdFilter.HEADER, malformed);
    MockHttpServletResponse response = new MockHttpServletResponse();

    String seen = run(request, response);

    String header = response.getHeader(RequestIdFilter.HEADER);
    assertThat(header).isNotEqualTo(malformed).doesNotContain("X-Evil");
    assertThat(UUID.fromString(header)).isNotNull();
    assertThat(seen).isEqualTo(header);
  }

  @Test
  void clearsMdcAfterRequest() throws Exception {
    run(new MockHttpServletRequest(), new MockHttpServletResponse());

    assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    assertThat(RequestIdFilter.currentRequestId()).isNull();
  }
}
