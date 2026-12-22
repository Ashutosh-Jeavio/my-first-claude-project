package com.capstone.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KeyedHasherTest {

  // RFC 4231 test case 2.
  @Test
  void hashesWithHmacSha256() {
    KeyedHasher hasher = new KeyedHasher(new AuditProperties("Jefe"));
    assertThat(hasher.hash("what do ya want for nothing?"))
        .isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
  }

  @Test
  void hashesWithSha256() {
    assertThat(Sha256.hex("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }

  @Test
  void theAuditKeyIsNeverPrinted() {
    assertThat(new AuditProperties("fake-audit-key-value").toString())
        .doesNotContain("fake-audit-key-value");
  }
}
