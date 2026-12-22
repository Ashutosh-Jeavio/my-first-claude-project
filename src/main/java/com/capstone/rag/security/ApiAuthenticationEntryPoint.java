package com.capstone.rag.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Logs a refused request and hands it to the MVC error advice, so the 401 body is the org envelope.
 */
class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private static final Logger SECURITY = LoggerFactory.getLogger("SECURITY");
  private static final Pattern UNSAFE = Pattern.compile("[\\p{Cc}\\p{Cf}\\u2028\\u2029]");

  private final HandlerExceptionResolver resolver;

  ApiAuthenticationEntryPoint(HandlerExceptionResolver resolver) {
    this.resolver = resolver;
  }

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException failure) {
    SECURITY.warn(
        "event=authentication_failed outcome=refused sourceIp={} path={}",
        request.getRemoteAddr(),
        UNSAFE.matcher(request.getRequestURI()).replaceAll(""));
    resolver.resolveException(request, response, null, failure);
  }
}
