package tn.lanci.identity.auth.infra.security.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;

/** 256-bit random tokens; only their SHA-256 hash is ever stored. */
@Component
public class SecureRandomTokenGenerator implements OpaqueTokenGenerator {

  private final SecureRandom random = new SecureRandom();

  @Override
  public RawToken newToken() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    return new RawToken(value, hash(value));
  }

  @Override
  public String hash(String rawValue) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(rawValue.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
