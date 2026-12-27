package tn.lanci.identity.auth.infra.security.totp;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.TotpService;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

/** RFC 6238: HMAC-SHA1, 6 digits, 30 second steps, one step of tolerance either side. */
@Component
public class Rfc6238TotpService implements TotpService {

  static final int STEP_SECONDS = 30;
  private static final int DIGITS = 6;

  private final SecureRandom random = new SecureRandom();

  @Override
  public String newSecret() {
    byte[] bytes = new byte[20];
    random.nextBytes(bytes);
    return Base32.encode(bytes);
  }

  @Override
  public String otpauthUri(EmailAddress account, String secret) {
    return "otpauth://totp/LANCI:" + account.value() + "?secret=" + secret
        + "&issuer=LANCI&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
  }

  @Override
  public OptionalLong matchingStep(String code, String secret, Instant now) {
    if (code == null || !code.matches("\\d{" + DIGITS + "}")) {
      return OptionalLong.empty();
    }
    long current = now.getEpochSecond() / STEP_SECONDS;
    for (long step = current - 1; step <= current + 1; step++) {
      if (constantTimeEquals(codeAt(secret, step), code)) {
        return OptionalLong.of(step);
      }
    }
    return OptionalLong.empty();
  }

  /** The code for a given time step; public within the package so tests can build valid codes. */
  String codeAt(String secret, long step) {
    try {
      Mac mac = Mac.getInstance("HmacSHA1");
      mac.init(new SecretKeySpec(Base32.decode(secret), "HmacSHA1"));
      byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
      int offset = hash[hash.length - 1] & 0x0F;
      int binary = ((hash[offset] & 0x7F) << 24) | ((hash[offset + 1] & 0xFF) << 16)
          | ((hash[offset + 2] & 0xFF) << 8) | (hash[offset + 3] & 0xFF);
      return String.format("%0" + DIGITS + "d", binary % (int) Math.pow(10, DIGITS));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HMAC-SHA1 is not available", e);
    }
  }

  private static boolean constantTimeEquals(String a, String b) {
    return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }
}
