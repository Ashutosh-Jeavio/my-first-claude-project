package com.capstone.rag.support;

import com.capstone.rag.config.Sha256;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Two obviously fake API callers in different tenants. */
public final class TestCallers {

  public static final String KEY = "test-key-0000000000000000000000000000000";
  public static final String OTHER_KEY = "test-key-9999999999999999999999999999999";

  private TestCallers() {}

  public static void register(DynamicPropertyRegistry registry) {
    register(registry, 0, "test-caller", KEY, "test-tenant");
    register(registry, 1, "other-caller", OTHER_KEY, "other-tenant");
  }

  private static void register(
      DynamicPropertyRegistry registry, int index, String id, String key, String tenant) {
    String prefix = "rag.security.callers[" + index + "].";
    registry.add(prefix + "id", () -> id);
    registry.add(prefix + "key-sha256", () -> Sha256.hex(key));
    registry.add(prefix + "tenant-id", () -> tenant);
    registry.add(prefix + "clearance", () -> "internal");
    registry.add(prefix + "roles", () -> "employee");
  }
}
