package tn.lanci.identity.auth.infra.security.crypto;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;

/** Argon2id with the OWASP minimum parameters (19 MiB, 2 iterations, 1 lane). */
@Component
public class Argon2PasswordHasher implements PasswordHasher {

  private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
  private final String dummyHash = encoder.encode("lanci-dummy-password-for-timing");

  @Override
  public String hash(String raw) {
    return encoder.encode(raw);
  }

  @Override
  public boolean matches(String raw, String hash) {
    return encoder.matches(raw, hash);
  }

  @Override
  public void dummyVerify() {
    encoder.matches("not-the-password", dummyHash);
  }
}
