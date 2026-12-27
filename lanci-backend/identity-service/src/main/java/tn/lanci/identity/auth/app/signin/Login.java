package tn.lanci.identity.auth.app.signin;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.LoginCommand;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.app.secondfactor.SecondFactorLogin;
import tn.lanci.identity.auth.app.session.SessionIssuer;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/**
 * A-03 and BO-01: sign in. Wrong passwords and codes must keep their effect (the failure counter)
 * even though an exception is thrown, hence noRollbackFor.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class Login {

  private final UserRepository users;
  private final PasswordHasher hasher;
  private final SecondStepVerifier secondStep;
  private final SecondFactorLogin secondFactor;
  private final LoginFailures failures;
  private final SessionIssuer sessions;
  private final Clock clock;

  Login(UserRepository users, PasswordHasher hasher, SecondStepVerifier secondStep,
      SecondFactorLogin secondFactor, LoginFailures failures, SessionIssuer sessions, Clock clock) {
    this.users = users;
    this.hasher = hasher;
    this.secondStep = secondStep;
    this.secondFactor = secondFactor;
    this.failures = failures;
    this.sessions = sessions;
    this.clock = clock;
  }

  public SessionResult execute(LoginCommand cmd) {
    Instant now = clock.instant();
    User user = lookup(cmd.email()).orElse(null);
    if (user == null || user.passwordHash() == null) {
      hasher.dummyVerify(); // same time as a real check, so unknown emails cannot be told apart
      throw failures.unknownAccount();
    }
    refuseIfLocked(user, now);
    String password = cmd.password() == null ? "" : cmd.password();
    if (!hasher.matches(password, user.passwordHash())) {
      throw failures.wrongPassword(user, now);
    }
    refuseUnusableAccount(user, cmd);
    if (user.requiresMfa()) {
      secondStep.verify(user, cmd.otp(), now);
    } else {
      secondFactor.requireIfEnabled(user, cmd.app(), now); // opt-in second step of students and businesses
    }
    user.recordSuccess();
    users.save(user);
    return sessions.startSession(user, cmd.app());
  }

  private void refuseIfLocked(User user, Instant now) {
    boolean hadLock = user.status() == UserStatus.LOCKED;
    user.clearExpiredLock(now);
    if (user.isLocked(now)) {
      throw failures.locked(user.lockedUntil(), now);
    }
    if (hadLock) {
      users.save(user); // persist the reset so counting starts again from zero
    }
  }

  private static void refuseUnusableAccount(User user, LoginCommand cmd) {
    switch (user.status()) {
      case PENDING_EMAIL -> throw new AuthException(AuthError.EMAIL_NOT_CONFIRMED, "Confirm your email first");
      case SUSPENDED -> throw new AuthException(AuthError.ACCOUNT_SUSPENDED, "This account is suspended");
      default -> { }
    }
    if (!user.canUse(cmd.app())) {
      throw user.requiresMfa()
          ? new AuthException(AuthError.USE_BACK_OFFICE, "Team accounts sign in on the back office")
          : new AuthException(AuthError.FORBIDDEN, "This account cannot sign in here");
    }
  }

  private Optional<User> lookup(String rawEmail) {
    try {
      return users.findByEmail(EmailAddress.of(rawEmail));
    } catch (AuthException e) {
      return Optional.empty();
    }
  }
}
