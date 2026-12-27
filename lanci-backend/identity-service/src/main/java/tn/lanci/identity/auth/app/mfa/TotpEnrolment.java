package tn.lanci.identity.auth.app.mfa;

import java.time.Clock;
import java.time.Instant;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.app.port.TokenPorts.TotpSecretRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.SecretCipher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.TotpService;
import tn.lanci.identity.auth.app.session.SessionIssuer;
import tn.lanci.identity.auth.app.signin.LoginFailures;
import tn.lanci.identity.auth.domain.credential.TotpSecret;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.user.User;

/**
 * BO-01: a staff member's first sign-in. Step 1 creates a secret (EnrolTotp), step 2 proves the
 * authenticator app works (ActivateTotp) and opens the session.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class TotpEnrolment {

  private final UserRepository users;
  private final TotpSecretRepository totpSecrets;
  private final TotpService totp;
  private final SecretCipher cipher;
  private final SessionIssuer sessions;
  private final LoginFailures failures;
  private final Clock clock;

  TotpEnrolment(UserRepository users, TotpSecretRepository totpSecrets, TotpService totp,
      SecretCipher cipher, SessionIssuer sessions, LoginFailures failures, Clock clock) {
    this.users = users;
    this.totpSecrets = totpSecrets;
    this.totp = totp;
    this.cipher = cipher;
    this.sessions = sessions;
    this.failures = failures;
    this.clock = clock;
  }

  /** EnrolTotp: only for a staff account that is not enrolled yet. */
  public TotpSetup start(UUID userId) {
    Instant now = clock.instant();
    User user = staff(userId);
    TotpSecret existing = totpSecrets.findByUser(userId).orElse(null);
    if (existing != null && existing.isConfirmed()) {
      throw new AuthException(AuthError.FORBIDDEN, "Authenticator app already set up");
    }
    String secret = totp.newSecret();
    String encrypted = cipher.encrypt(secret);
    TotpSecret toStore =
        existing == null
            ? new TotpSecret(userId, encrypted, cipher.keyId(), null, 0)
            : replace(existing, encrypted);
    totpSecrets.save(toStore, now);
    return new TotpSetup(totp.otpauthUri(user.email(), secret), secret);
  }

  /** ActivateTotp: checks the first code, then signs the user in with mfa=true. */
  public SessionResult activate(UUID userId, String code, ClientApp app) {
    Instant now = clock.instant();
    User user = staff(userId);
    if (!user.canUse(app)) {
      throw new AuthException(AuthError.FORBIDDEN, "This account cannot sign in here");
    }
    TotpSecret secret =
        totpSecrets
            .findByUser(userId)
            .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Start the setup first"));
    if (secret.isConfirmed()) {
      throw new AuthException(AuthError.FORBIDDEN, "Authenticator app already set up");
    }
    OptionalLong step =
        totp.matchingStep(code == null ? "" : code.trim(), cipher.decrypt(secret.secretEncrypted()), now);
    if (step.isEmpty()) {
      throw failures.wrongCode(user, now);
    }
    secret.confirm(step.getAsLong(), now);
    totpSecrets.save(secret, now);
    user.recordSuccess();
    users.save(user);
    return sessions.startSession(user, app);
  }

  private User staff(UUID userId) {
    User user =
        users.findById(userId).orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
    if (!user.requiresMfa()) {
      throw new AuthException(AuthError.FORBIDDEN, "Only team accounts use an authenticator app");
    }
    return user;
  }

  private static TotpSecret replace(TotpSecret existing, String encrypted) {
    existing.replaceSecret(encrypted);
    return existing;
  }
}
