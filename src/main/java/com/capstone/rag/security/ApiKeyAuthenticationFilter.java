package com.capstone.rag.security;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.SecurityProperties;
import com.capstone.rag.config.Sha256;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resolves {@code Authorization: Bearer <key>} to its configured caller (API-11). Anything else
 * leaves the request unauthenticated, so the chain refuses it (API-02). Not a bean: a filter bean
 * would also be registered with the servlet container.
 */
class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

  private static final Pattern BEARER = Pattern.compile("^Bearer ([A-Za-z0-9_-]{32,128})$");

  private final List<SecurityProperties.Caller> callers;

  ApiKeyAuthenticationFilter(SecurityProperties properties) {
    this.callers = properties.callers();
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    resolve(request.getHeader(HttpHeaders.AUTHORIZATION))
        .ifPresent(caller -> authenticate(request, caller));
    chain.doFilter(request, response);
  }

  private Optional<CallerIdentity> resolve(String authorization) {
    if (authorization == null) {
      return Optional.empty();
    }
    var matcher = BEARER.matcher(authorization);
    if (!matcher.matches()) {
      return Optional.empty();
    }
    byte[] presented = Sha256.hex(matcher.group(1)).getBytes(StandardCharsets.US_ASCII);
    CallerIdentity found = null;
    // Every hash is compared, so the time taken doesn't say which caller matched.
    for (SecurityProperties.Caller caller : callers) {
      byte[] expected = caller.keySha256().getBytes(StandardCharsets.US_ASCII);
      if (MessageDigest.isEqual(presented, expected)) {
        found =
            new CallerIdentity(caller.id(), caller.tenantId(), caller.clearance(), caller.roles());
      }
    }
    return Optional.ofNullable(found);
  }

  private static void authenticate(HttpServletRequest request, CallerIdentity caller) {
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(caller, null, List.of()));
    SecurityContextHolder.setContext(context);
    request.setAttribute(CallerIdentity.REQUEST_ATTRIBUTE, caller.callerId());
  }
}
