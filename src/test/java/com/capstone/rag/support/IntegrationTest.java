package com.capstone.rag.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Starts the application against a throwaway pgvector container. The service connection replaces
 * the datasource, so the placeholder connection values are never used.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
    properties = {
      "PGVECTOR_URL=jdbc:postgresql://localhost:5432/unused",
      "PGVECTOR_USER=test",
      "PGVECTOR_PASSWORD=test",
      "VOYAGE_API_KEY=test-voyage-key",
      "GEMINI_API_KEY=test-gemini-key",
      "RAG_AUDIT_HMAC_KEY=test-audit-key-0123456789-0123456789"
    })
@Import(PgVectorContainerConfig.class)
@Tag("integration")
public @interface IntegrationTest {}
