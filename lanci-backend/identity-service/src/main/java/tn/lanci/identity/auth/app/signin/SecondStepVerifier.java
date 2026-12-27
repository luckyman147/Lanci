package tn.lanci.identity.auth.app.signin;

import java.time.Instant;
import java.util.Map;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.TokenPorts.TotpSecretRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessToken;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessTokenIssuer;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.SecretCipher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.TotpService;
import tn.lanci.identity.auth.domain.credential.TotpSecret;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;

/** BO-01: the authenticator-app code every team member must give after the password. */
@Component
public class SecondStepVerifier {

  private final TotpSecretRepository totpSecrets;
  private final TotpService totp;
  private final SecretCipher cipher;
  private final AccessTokenIssuer accessTokens;
  private final LoginFailures failures;

  SecondStepVerifier(TotpSecretRepository totpSecrets, TotpService totp, SecretCipher cipher,
      AccessTokenIssuer accessTokens, LoginFailures failures) {
    this.totpSecrets = totpSecrets;
    this.totp = totp;
    this.cipher = cipher;
    this.accessTokens = accessTokens;
    this.failures = failures;
  }

  /**
   * @throws AuthException MFA_ENROLMENT_REQUIRED (with a short enrolment token) when the user has no
   *     confirmed secret yet, MFA_REQUIRED when no code was sent, INVALID_OTP when it is wrong
   */
  public void verify(User user, String otp, Instant now) {
    TotpSecret secret = totpSecrets.findByUser(user.id()).orElse(null);
    if (secret == null || !secret.isConfirmed()) {
      AccessToken enrolment = accessTokens.issueEnrolment(user.id(), user.roles());
      throw new AuthException(AuthError.MFA_ENROLMENT_REQUIRED,
          "Set up your authenticator app first", Map.of("enrolmentToken", enrolment.value()));
    }
    if (otp == null || otp.isBlank()) {
      throw new AuthException(AuthError.MFA_REQUIRED, "Enter the code from your authenticator app");
    }
    OptionalLong step = totp.matchingStep(otp.trim(), cipher.decrypt(secret.secretEncrypted()), now);
    if (step.isEmpty() || !secret.acceptStep(step.getAsLong())) {
      throw failures.wrongCode(user, now);
    }
    totpSecrets.save(secret, now);
  }
}
