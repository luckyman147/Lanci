package tn.lanci.identity.verification.infra.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.domain.cin.SealedCin;
import tn.lanci.identity.verification.infra.config.VerificationKeys;

/**
 * The CIN number is encrypted (so a reviewer can read it) and keyed-hashed with a secret pepper (so
 * the same number is found on another account without decrypting anything). A stolen database alone
 * cannot be searched for a given CIN: the pepper is not in it.
 */
@Component
public class HmacCinVault implements CinVault {

  private final VerificationKeys keys;

  HmacCinVault(VerificationKeys keys) {
    this.keys = keys;
  }

  @Override
  public SealedCin seal(String cin) {
    String encrypted = Base64.getEncoder().encodeToString(
        Gcm.seal(keys.master(), cin.getBytes(StandardCharsets.UTF_8)));
    return new SealedCin(keys.keyId() + ":" + encrypted, hash(cin), cin.substring(Math.max(0, cin.length() - 4)));
  }

  @Override
  public String open(SealedCin sealed) {
    String stored = sealed.encrypted();
    byte[] plain = Gcm.open(keys.master(), Base64.getDecoder().decode(stored.substring(stored.indexOf(':') + 1)));
    return new String(plain, StandardCharsets.UTF_8);
  }

  @Override
  public String hash(String cin) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(keys.pepper(), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(cin.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Hashing failed", e);
    }
  }
}
