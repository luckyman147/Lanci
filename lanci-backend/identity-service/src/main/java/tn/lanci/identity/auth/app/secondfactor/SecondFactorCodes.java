package tn.lanci.identity.auth.app.secondfactor;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.AuthModels.EmailCodeSent;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.ChallengeRepository;
import tn.lanci.identity.auth.app.port.TokenPorts.TotpSecretRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.SecretCipher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.TotpService;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;
import tn.lanci.identity.auth.domain.credential.TotpSecret;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.platform.outbox.Outbox;

/** The two ways to prove the second step: send and check an email code, check an authenticator-app code. */
@Component
class SecondFactorCodes {

  /** Emails of codes one person may trigger per hour, over all their sign-ins and settings changes. */
  static final int PER_USER_PER_HOUR = 10;

  private static final SecureRandom RANDOM = new SecureRandom();

  private final TotpSecretRepository totpSecrets;
  private final TotpService totp;
  private final SecretCipher cipher;
  private final OpaqueTokenGenerator tokens;
  private final ChallengeRepository challenges;
  private final Outbox outbox;

  SecondFactorCodes(TotpSecretRepository totpSecrets, TotpService totp, SecretCipher cipher,
      OpaqueTokenGenerator tokens, ChallengeRepository challenges, Outbox outbox) {
    this.totpSecrets = totpSecrets;
    this.totp = totp;
    this.cipher = cipher;
    this.tokens = tokens;
    this.challenges = challenges;
    this.outbox = outbox;
  }

  /** What the person can pick at sign-in: email always, the authenticator app once it is set up. */
  List<SecondFactorMethod> methodsOf(UUID userId) {
    boolean app = totpSecrets.findByUser(userId).map(TotpSecret::isConfirmed).orElse(false);
    return app ? List.of(SecondFactorMethod.TOTP, SecondFactorMethod.EMAIL) : List.of(SecondFactorMethod.EMAIL);
  }

  /** Sends a new six-digit code (rate limited) and replaces the previous one of this challenge. */
  EmailCodeSent sendEmail(User user, SecondFactorChallenge challenge, Instant now) {
    if (!challenge.isOpen(now)) {
      throw new AuthException(AuthError.TOKEN_EXPIRED, "This verification expired. Start again.");
    }
    long wait = challenge.secondsUntilResend(now);
    if (wait > 0) {
      throw limited("Wait a moment before asking for another code", wait);
    }
    if (challenge.sendsExhausted()) {
      throw limited("Too many codes were sent. Start again later.", SecondFactorChallenge.LIFETIME.toSeconds());
    }
    if (challenges.sendsSince(user.id(), now.minus(Duration.ofHours(1))) >= PER_USER_PER_HOUR) {
      throw limited("Too many codes were sent. Try again later.", Duration.ofHours(1).toSeconds());
    }
    String code = String.format("%06d", RANDOM.nextInt(1_000_000));
    challenge.recordSend(hash(challenge, code), now);
    challenges.save(challenge);
    outbox.append(
        "user.second-factor-code",
        Map.of(
            "userId", user.id().toString(),
            "email", user.email().value(),
            "firstName", user.profile().firstName(),
            "locale", user.profile().locale()),
        Map.of("code", code));
    return new EmailCodeSent(SecondFactorChallenge.RESEND_AFTER.toSeconds(), SecondFactorChallenge.CODE_LIFETIME.toSeconds());
  }

  boolean emailCodeMatches(SecondFactorChallenge challenge, String code, Instant now) {
    String clean = clean(code);
    return clean != null && challenge.matchesEmailCode(hash(challenge, clean), now);
  }

  /** A confirmed authenticator code that was not used before; accepting it records its time step. */
  boolean totpMatches(UUID userId, String code, Instant now) {
    String clean = clean(code);
    TotpSecret secret = totpSecrets.findByUser(userId).orElse(null);
    if (clean == null || secret == null || !secret.isConfirmed()) {
      return false;
    }
    OptionalLong step = totp.matchingStep(clean, cipher.decrypt(secret.secretEncrypted()), now);
    if (step.isEmpty() || !secret.acceptStep(step.getAsLong())) {
      return false;
    }
    totpSecrets.save(secret, now);
    return true;
  }

  private String hash(SecondFactorChallenge challenge, String code) {
    return tokens.hash(challenge.id() + ":" + code);
  }

  private static String clean(String code) {
    if (code == null) {
      return null;
    }
    String trimmed = code.replace(" ", "").trim();
    return trimmed.matches("\\d{6}") ? trimmed : null;
  }

  static AuthException limited(String message, long retryAfterSeconds) {
    return new AuthException(AuthError.RATE_LIMITED, message, Map.of("retryAfterSeconds", retryAfterSeconds));
  }
}
