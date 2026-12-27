package tn.lanci.identity.verification.infra.config;

import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * The verification keys, separate from the auth keys (architecture v1.3: own keys for identity
 * documents). Both come from the secret store; they are never in the repository.
 */
public record VerificationKeys(SecretKey master, byte[] pepper, String keyId) {

  public static VerificationKeys of(String masterBase64, String pepperBase64, String keyId) {
    byte[] master = decode("lanci.verification.master-key", masterBase64);
    byte[] pepper = decode("lanci.verification.cin-pepper", pepperBase64);
    if (master.length != 32) {
      throw new IllegalStateException("lanci.verification.master-key must be 32 bytes, base64 encoded");
    }
    if (pepper.length < 32) {
      throw new IllegalStateException("lanci.verification.cin-pepper must be at least 32 bytes, base64 encoded");
    }
    return new VerificationKeys(new SecretKeySpec(master, "AES"), pepper, keyId);
  }

  private static byte[] decode(String name, String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(name + " is not set");
    }
    return Base64.getDecoder().decode(value.trim());
  }
}
