package tn.lanci.identity.auth.infra.security.totp;

import java.time.Instant;

/** Builds the code an authenticator app would show at a given time (tests only). */
public final class TotpTestCodes {

  private TotpTestCodes() {}

  public static String code(String secret, Instant at) {
    return new Rfc6238TotpService().codeAt(secret, at.getEpochSecond() / Rfc6238TotpService.STEP_SECONDS);
  }
}
