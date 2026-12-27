package tn.lanci.identity.auth.app.secondfactor;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.EmailCodeSent;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.ChallengeRepository;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.Setting;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.SettingRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.app.session.SessionIssuer;
import tn.lanci.identity.auth.app.signin.LoginFailures;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge.Purpose;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/**
 * The second step of a sign-in for a student or business that turned it on. A correct password creates a
 * challenge and answers MFA_REQUIRED with its token; the person then picks a method, optionally asks for an email
 * code, and sends the code. Wrong codes count like wrong passwords (lockout) and burn the challenge after five.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class SecondFactorLogin {

  private final SettingRepository settings;
  private final ChallengeRepository challenges;
  private final SecondFactorCodes codes;
  private final OpaqueTokenGenerator tokens;
  private final UserRepository users;
  private final SessionIssuer sessions;
  private final LoginFailures failures;
  private final Clock clock;

  SecondFactorLogin(SettingRepository settings, ChallengeRepository challenges, SecondFactorCodes codes,
      OpaqueTokenGenerator tokens, UserRepository users, SessionIssuer sessions, LoginFailures failures,
      Clock clock) {
    this.settings = settings;
    this.challenges = challenges;
    this.codes = codes;
    this.tokens = tokens;
    this.users = users;
    this.sessions = sessions;
    this.failures = failures;
    this.clock = clock;
  }

  /**
   * Called by the sign-in after the password was right. Does nothing when the person did not turn the step on.
   *
   * @throws AuthException MFA_REQUIRED with {@code challengeToken}, {@code methods}, {@code preferredMethod}
   */
  public void requireIfEnabled(User user, ClientApp app, Instant now) {
    Setting setting = settings.find(user.id()).orElse(null);
    if (setting == null || !setting.enabled()) {
      return;
    }
    RawToken token = tokens.newToken();
    challenges.save(SecondFactorChallenge.forLogin(user.id(), token.hash(), app, now));
    List<String> methods = codes.methodsOf(user.id()).stream().map(Enum::name).toList();
    throw new AuthException(AuthError.MFA_REQUIRED, "Verify it is you to finish signing in",
        Map.of("challengeToken", token.value(), "methods", methods,
            "preferredMethod", setting.preferred().name()));
  }

  /** Sends (or sends again) the email code of a pending sign-in. */
  public EmailCodeSent sendEmailCode(String challengeToken) {
    Instant now = clock.instant();
    SecondFactorChallenge challenge = find(challengeToken);
    User user = usable(challenge, now);
    return codes.sendEmail(user, challenge, now);
  }

  public SessionResult verify(String challengeToken, SecondFactorMethod method, String code, ClientApp app) {
    Instant now = clock.instant();
    SecondFactorChallenge challenge = find(challengeToken);
    if (!challenge.isOpen(now)) {
      throw new AuthException(AuthError.TOKEN_EXPIRED, "This verification expired. Sign in again.");
    }
    if (challenge.app() != app) {
      throw new AuthException(AuthError.TOKEN_INVALID, "This verification is not valid. Sign in again.");
    }
    User user = usable(challenge, now);
    if (method == null || !codes.methodsOf(user.id()).contains(method)) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "This method is not available for your account");
    }
    boolean right = method == SecondFactorMethod.TOTP
        ? codes.totpMatches(user.id(), code, now)
        : codes.emailCodeMatches(challenge, code, now);
    if (!right) {
      challenge.registerWrongAnswer();
      challenges.save(challenge);
      throw failures.wrongCode(user, now);
    }
    challenge.consume(now);
    challenges.save(challenge);
    user.recordSuccess();
    users.save(user);
    return sessions.startSession(user, challenge.app());
  }

  private SecondFactorChallenge find(String token) {
    SecondFactorChallenge challenge = token == null || token.isBlank() ? null
        : challenges.findByTokenHash(tokens.hash(token.trim())).orElse(null);
    if (challenge == null || challenge.purpose() != Purpose.LOGIN) {
      throw new AuthException(AuthError.TOKEN_INVALID, "This verification is not valid. Sign in again.");
    }
    return challenge;
  }

  /** The account may have been suspended or locked since the password step. */
  private User usable(SecondFactorChallenge challenge, Instant now) {
    User user = users.findById(challenge.userId())
        .orElseThrow(() -> new AuthException(AuthError.TOKEN_INVALID, "This verification is not valid. Sign in again."));
    if (user.status() == UserStatus.SUSPENDED) {
      throw new AuthException(AuthError.ACCOUNT_SUSPENDED, "This account is suspended");
    }
    if (user.isLocked(now)) {
      throw failures.locked(user.lockedUntil(), now);
    }
    return user;
  }
}
