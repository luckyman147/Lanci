package tn.lanci.identity.auth.app.secondfactor;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.EmailCodeSent;
import tn.lanci.identity.auth.app.AuthModels.SecondFactorView;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.ChallengeRepository;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.Setting;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.SettingRepository;
import tn.lanci.identity.auth.app.port.TokenPorts.TotpSecretRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.SecretCipher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.TotpService;
import tn.lanci.identity.auth.app.signin.LoginFailures;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge.Purpose;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;
import tn.lanci.identity.auth.domain.credential.TotpSecret;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.user.User;

/**
 * Account settings of a student or business: turn the second step on with an authenticator app (QR setup,
 * confirmed by a first code) or with email codes, change the method offered first, turn it off again.
 * Wrong codes must keep their effect, hence noRollbackFor.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class SecondFactorSettings {

  private final UserRepository users;
  private final SettingRepository settings;
  private final ChallengeRepository challenges;
  private final TotpSecretRepository totpSecrets;
  private final TotpService totp;
  private final SecretCipher cipher;
  private final SecondFactorCodes codes;
  private final PasswordHasher hasher;
  private final LoginFailures failures;
  private final Clock clock;

  SecondFactorSettings(UserRepository users, SettingRepository settings, ChallengeRepository challenges,
      TotpSecretRepository totpSecrets, TotpService totp, SecretCipher cipher, SecondFactorCodes codes,
      PasswordHasher hasher, LoginFailures failures, Clock clock) {
    this.users = users;
    this.settings = settings;
    this.challenges = challenges;
    this.totpSecrets = totpSecrets;
    this.totp = totp;
    this.cipher = cipher;
    this.codes = codes;
    this.hasher = hasher;
    this.failures = failures;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public SecondFactorView view(UUID userId) {
    selfService(userId);
    return viewOf(userId);
  }

  /** Step 1 of the authenticator app: a new secret (shown as QR code and as text); nothing is on yet. */
  public TotpSetup startTotp(UUID userId) {
    User user = selfService(userId);
    TotpSecret existing = totpSecrets.findByUser(userId).orElse(null);
    if (existing != null && existing.isConfirmed()) {
      throw new AuthException(AuthError.FORBIDDEN, "Authenticator app already set up");
    }
    String secret = totp.newSecret();
    String encrypted = cipher.encrypt(secret);
    TotpSecret toStore = existing == null ? new TotpSecret(userId, encrypted, cipher.keyId(), null, 0) : existing;
    if (existing != null) {
      existing.replaceSecret(encrypted);
    }
    totpSecrets.save(toStore, clock.instant());
    return new TotpSetup(totp.otpauthUri(user.email(), secret), secret);
  }

  /** Step 2: the first code proves the app works; the step is then on and the app is offered first. */
  public SecondFactorView confirmTotp(UUID userId, String code) {
    selfService(userId);
    Instant now = clock.instant();
    TotpSecret secret = totpSecrets.findByUser(userId)
        .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Start the setup first"));
    if (secret.isConfirmed()) {
      throw new AuthException(AuthError.FORBIDDEN, "Authenticator app already set up");
    }
    OptionalLong step =
        totp.matchingStep(code == null ? "" : code.replace(" ", "").trim(), cipher.decrypt(secret.secretEncrypted()), now);
    if (step.isEmpty()) {
      throw new AuthException(AuthError.INVALID_OTP, "The code is not correct");
    }
    secret.confirm(step.getAsLong(), now);
    totpSecrets.save(secret, now);
    settings.save(new Setting(userId, true, SecondFactorMethod.TOTP), now);
    return viewOf(userId);
  }

  /** Sends a code to the account email, to turn the email method on or to turn the step off. */
  public EmailCodeSent sendEmailCode(UUID userId, Purpose purpose) {
    User user = selfService(userId);
    Instant now = clock.instant();
    boolean enabled = isEnabled(userId);
    if (purpose == Purpose.ENABLE_EMAIL && enabled) {
      throw new AuthException(AuthError.FORBIDDEN, "The second step is already on");
    }
    if (purpose == Purpose.DISABLE && !enabled) {
      throw new AuthException(AuthError.FORBIDDEN, "The second step is not on");
    }
    if (purpose == Purpose.LOGIN) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "Unknown purpose");
    }
    SecondFactorChallenge challenge = challenges.findLatest(userId, purpose).filter(c -> c.isOpen(now))
        .orElseGet(() -> SecondFactorChallenge.forSettings(userId, purpose, ClientApp.WEB, now));
    return codes.sendEmail(user, challenge, now);
  }

  /** Turns the step on with email codes, after the person typed the code that was sent. */
  public SecondFactorView enableEmail(UUID userId, String code) {
    selfService(userId);
    Instant now = clock.instant();
    if (isEnabled(userId)) {
      throw new AuthException(AuthError.FORBIDDEN, "The second step is already on");
    }
    SecondFactorChallenge challenge = answered(userId, Purpose.ENABLE_EMAIL, code, now);
    challenge.consume(now);
    challenges.save(challenge);
    settings.save(new Setting(userId, true, SecondFactorMethod.EMAIL), now);
    return viewOf(userId);
  }

  /** Changes the method offered first at sign-in; the authenticator app must be set up to be chosen. */
  public SecondFactorView setMethod(UUID userId, SecondFactorMethod method) {
    selfService(userId);
    if (!isEnabled(userId)) {
      throw new AuthException(AuthError.FORBIDDEN, "Turn the second step on first");
    }
    if (!codes.methodsOf(userId).contains(method)) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "Set up the authenticator app first");
    }
    settings.save(new Setting(userId, true, method), clock.instant());
    return viewOf(userId);
  }

  /** Turning the step off asks for the password and a current code (authenticator app or email). */
  public void disable(UUID userId, String password, SecondFactorMethod method, String code) {
    User user = selfService(userId);
    Instant now = clock.instant();
    if (!isEnabled(userId)) {
      throw new AuthException(AuthError.FORBIDDEN, "The second step is not on");
    }
    if (user.passwordHash() == null || !hasher.matches(password == null ? "" : password, user.passwordHash())) {
      throw failures.wrongPassword(user, now);
    }
    if (method == null || !codes.methodsOf(userId).contains(method)) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "This method is not available for your account");
    }
    SecondFactorChallenge challenge = null;
    boolean right;
    if (method == SecondFactorMethod.TOTP) {
      right = codes.totpMatches(userId, code, now);
    } else {
      challenge = challenges.findLatest(userId, Purpose.DISABLE).filter(c -> c.isOpen(now))
          .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Ask for a code first"));
      right = codes.emailCodeMatches(challenge, code, now);
      if (!right) {
        challenge.registerWrongAnswer();
        challenges.save(challenge);
      }
    }
    if (!right) {
      throw failures.wrongCode(user, now);
    }
    if (challenge != null) {
      challenge.consume(now);
      challenges.save(challenge);
    }
    settings.delete(userId);
    totpSecrets.deleteByUser(userId);
  }

  private SecondFactorChallenge answered(UUID userId, Purpose purpose, String code, Instant now) {
    SecondFactorChallenge challenge = challenges.findLatest(userId, purpose).filter(c -> c.isOpen(now))
        .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Ask for a code first"));
    if (!codes.emailCodeMatches(challenge, code, now)) {
      challenge.registerWrongAnswer();
      challenges.save(challenge);
      throw new AuthException(AuthError.INVALID_OTP, "The code is not correct");
    }
    return challenge;
  }

  private boolean isEnabled(UUID userId) {
    return settings.find(userId).map(Setting::enabled).orElse(false);
  }

  private SecondFactorView viewOf(UUID userId) {
    Setting setting = settings.find(userId).filter(Setting::enabled).orElse(null);
    List<SecondFactorMethod> methods = codes.methodsOf(userId);
    return new SecondFactorView(setting != null, setting == null ? null : setting.preferred().name(),
        methods.contains(SecondFactorMethod.TOTP), methods.stream().map(Enum::name).toList());
  }

  /** Students and businesses only: team accounts always use the authenticator app (BO-01). */
  private User selfService(UUID userId) {
    User user = users.findById(userId).orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
    if (user.requiresMfa()) {
      throw new AuthException(AuthError.FORBIDDEN, "Team accounts always use the authenticator app");
    }
    return user;
  }
}
