package com.capstone.rag.web;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.KeyedHasher;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Gives every request an ID and logs one line about it (SPRING-07). */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication
public class RequestIdFilter extends OncePerRequestFilter {

  public static final String MDC_KEY = "requestId";
  private static final String HEADER = "X-Request-Id";
  private static final Pattern UNSAFE = Pattern.compile("[\\p{Cc}\\p{Cf}\\u2028\\u2029]");
  private static final Logger LOG = LoggerFactory.getLogger(RequestIdFilter.class);

  private final KeyedHasher hasher;

  public RequestIdFilter(KeyedHasher hasher) {
    this.hasher = hasher;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String requestId = UUID.randomUUID().toString();
    long started = System.nanoTime();
    MDC.put(MDC_KEY, requestId);
    response.setHeader(HEADER, requestId);
    try {
      chain.doFilter(request, response);
    } finally {
      log(request, response.getStatus(), (System.nanoTime() - started) / 1_000_000);
      MDC.remove(MDC_KEY);
    }
  }

  private void log(HttpServletRequest request, int status, long millis) {
    Object caller = request.getAttribute(CallerIdentity.REQUEST_ATTRIBUTE);
    LOG.info(
        "request method={} path={} status={} durationMs={} caller={}",
        clean(request.getMethod()),
        clean(request.getRequestURI()),
        status,
        millis,
        caller == null ? "anonymous" : hasher.hash(caller.toString()));
  }

  private static String clean(String value) {
    return UNSAFE.matcher(value).replaceAll("");
  }
}
