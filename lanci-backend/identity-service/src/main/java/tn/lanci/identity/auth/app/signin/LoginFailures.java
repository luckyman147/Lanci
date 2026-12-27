package tn.lanci.identity.auth.app.signin;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.config.AuthProperties;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.credential.LockoutPolicy;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;

/**
 * Turns a wrong password or wrong code into the right error, and counts it. The count is one atomic
 * SQL statement, so parallel wrong attempts can neither skip the lock nor lose a count.
 */
@Component
public class LoginFailures {

  private final UserRepository users;
  private final LockoutPolicy lockout;
  private final AuthProperties props;

  LoginFailures(UserRepository users, LockoutPolicy lockout, AuthProperties props) {
    this.users = users;
    this.lockout = lockout;
    this.props = props;
  }

  /** The account does not exist (or has no password yet): same answer as a wrong password. */
  public AuthException unknownAccount() {
    return invalidCredentials(null);
  }

  public AuthException wrongPassword(User user, Instant now) {
    int count = count(user, now);
    return count >= lockout.maxAttempts()
        ? locked(now.plus(lockout.lockDuration()), now)
        : invalidCredentials(lockout.attemptsLeft(count));
  }

  /** A wrong or replayed code counts like a wrong password, so codes cannot be brute-forced. */
  public AuthException wrongCode(User user, Instant now) {
    int count = count(user, now);
    return count >= lockout.maxAttempts()
        ? locked(now.plus(lockout.lockDuration()), now)
        : new AuthException(AuthError.INVALID_OTP, "The code is not correct");
  }

  public AuthException locked(Instant until, Instant now) {
    long seconds = Math.max(1, Duration.between(now, until).toSeconds());
    return new AuthException(
        AuthError.ACCOUNT_LOCKED, "Too many attempts. Try again later.",
        Map.of("retryAfterSeconds", seconds));
  }

  private int count(User user, Instant now) {
    return users.registerFailureAtomically(
        user.id(), lockout.maxAttempts(), now.plus(lockout.lockDuration()));
  }

  private AuthException invalidCredentials(Integer attemptsLeft) {
    Map<String, Object> details = new HashMap<>();
    if (attemptsLeft != null && props.exposeAttemptsLeft()) {
      details.put("attemptsLeft", attemptsLeft);
    }
    return new AuthException(
        AuthError.INVALID_CREDENTIALS, "Email or password is not correct", details);
  }
}
