package tn.lanci.identity.auth.infra.security.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;

class SecureRandomTokenGeneratorTest {

  private final SecureRandomTokenGenerator generator = new SecureRandomTokenGenerator();

  @Test
  void tokensAre256BitsUniqueAndUrlSafe() {
    RawToken a = generator.newToken();
    RawToken b = generator.newToken();

    assertThat(a.value()).hasSize(43).matches("[A-Za-z0-9_-]+").isNotEqualTo(b.value());
  }

  @Test
  void onlyTheHashIsStoredAndItIsStable() {
    RawToken token = generator.newToken();

    assertThat(token.hash()).isEqualTo(generator.hash(token.value())).hasSize(64).doesNotContain(token.value());
    assertThat(generator.hash("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }

  @Test
  void passwordsAreHashedWithArgon2idAndVerified() {
    Argon2PasswordHasher hasher = new Argon2PasswordHasher();
    String hash = hasher.hash("correct-horse-battery-1");

    assertThat(hash).startsWith("$argon2id$").isNotEqualTo(hasher.hash("correct-horse-battery-1"));
    assertThat(hasher.matches("correct-horse-battery-1", hash)).isTrue();
    assertThat(hasher.matches("wrong", hash)).isFalse();
  }
}
