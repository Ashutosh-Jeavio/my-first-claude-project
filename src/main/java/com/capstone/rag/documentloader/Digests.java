package com.capstone.rag.documentloader;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** SHA-256 for document hashes and IDs. */
public final class Digests {

  private Digests() {}

  public static String sha256Hex(byte[] content) {
    return HexFormat.of().formatHex(digest(content));
  }

  public static byte[] sha256(String text) {
    return digest(text.getBytes(StandardCharsets.UTF_8));
  }

  private static byte[] digest(byte[] content) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(content);
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("SHA-256 is required of every Java runtime", impossible);
    }
  }
}
