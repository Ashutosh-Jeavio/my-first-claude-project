package com.capstone.rag.generation;

import com.capstone.rag.config.GenerationProperties;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** The system prompts, loaded once, each carrying this start's canary (PI-24). */
@Component
class PromptTemplates {

  private static final int CANARY_BYTES = 16;

  private final String canary = randomCanary();
  private final String answerSystem;
  private final String ungroundedSystem;

  PromptTemplates(GenerationProperties properties) {
    this.answerSystem = fill(load("prompts/answer-system.st"), properties);
    this.ungroundedSystem = fill(load("prompts/ungrounded-system.st"), properties);
  }

  String answerSystem() {
    return answerSystem;
  }

  String ungroundedSystem() {
    return ungroundedSystem;
  }

  String canary() {
    return canary;
  }

  private String fill(String template, GenerationProperties properties) {
    return template.replace("{canary}", canary).replace("{fallback}", properties.fallbackAnswer());
  }

  private static String load(String path) {
    try (InputStream stream = new ClassPathResource(path).getInputStream()) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException missing) {
      throw new UncheckedIOException("A prompt resource is missing: " + path, missing);
    }
  }

  private static String randomCanary() {
    byte[] bytes = new byte[CANARY_BYTES];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
