package tn.lanci.identity.verification.infra.crypto;

import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentCrypto;
import tn.lanci.identity.verification.app.port.VerificationPorts.SealedFile;
import tn.lanci.identity.verification.infra.config.VerificationKeys;

/**
 * Every file gets its own random 256-bit key. That key is wrapped with the verification master key
 * and stored beside the file's row; the storage provider only ever sees ciphertext.
 */
@Component
public class AesDocumentCrypto implements DocumentCrypto {

  private final VerificationKeys keys;
  private final SecureRandom random = new SecureRandom();

  AesDocumentCrypto(VerificationKeys keys) {
    this.keys = keys;
  }

  @Override
  public SealedFile encrypt(byte[] plain) {
    byte[] dataKey = new byte[32];
    random.nextBytes(dataKey);
    byte[] encrypted = Gcm.seal(new SecretKeySpec(dataKey, "AES"), plain);
    String wrapped = keys.keyId() + ":" + Base64.getEncoder().encodeToString(Gcm.seal(keys.master(), dataKey));
    return new SealedFile(wrapped, encrypted);
  }

  @Override
  public byte[] decrypt(String wrappedKey, byte[] encrypted) {
    int split = wrappedKey.indexOf(':');
    if (split < 0 || !wrappedKey.substring(0, split).equals(keys.keyId())) {
      throw new IllegalStateException("Unknown encryption key id");
    }
    byte[] dataKey = Gcm.open(keys.master(), Base64.getDecoder().decode(wrappedKey.substring(split + 1)));
    SecretKey key = new SecretKeySpec(dataKey, "AES");
    return Gcm.open(key, encrypted);
  }
}
