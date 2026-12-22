package com.capstone.rag.config;

import java.util.Set;

/** A verified caller. Built from configuration only, never from request input (API-06). */
public record CallerIdentity(
    String callerId, String tenantId, SensitivityLabel clearance, Set<String> roles) {

  /** The request attribute that holds the authenticated caller's ID, for the request log. */
  public static final String REQUEST_ATTRIBUTE = "rag.callerId";

  public CallerIdentity {
    roles = roles == null ? Set.of() : Set.copyOf(roles);
  }
}
