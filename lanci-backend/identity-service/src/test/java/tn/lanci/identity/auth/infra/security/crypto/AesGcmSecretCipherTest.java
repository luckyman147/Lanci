package tn.lanci.identity.auth.infra.security.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmSecretCipherTest {

  private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

  private final AesGcmSecretCipher cipher = new AesGcmSecretCipher(KEY, "k1");

  @Test
  void roundTripsAndNeverRepeatsACiphertext() {
    String a = cipher.encrypt("JBSWY3DPEHPK3PXP");
    String b = cipher.encrypt("JBSWY3DPEHPK3PXP");

    assertThat(a).startsWith("k1:").isNotEqualTo(b).doesNotContain("JBSWY3DPEHPK3PXP");
    assertThat(cipher.decrypt(a)).isEqualTo("JBSWY3DPEHPK3PXP");
  }

  @Test
  void aTamperedValueIsRejected() {
    String stored = cipher.encrypt("secret");
    String tampered = stored.substring(0, stored.length() - 4) + "AAAA";
    assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void anUnknownKeyIdIsRejected() {
    String stored = new AesGcmSecretCipher(KEY, "k0").encrypt("secret");
    assertThatThrownBy(() -> cipher.decrypt(stored)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void theKeyMustBe32Bytes() {
    assertThatThrownBy(() -> new AesGcmSecretCipher(Base64.getEncoder().encodeToString(new byte[16]), "k1"))
        .isInstanceOf(IllegalStateException.class);
  }
}
