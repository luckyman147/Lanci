package tn.lanci.identity.auth.app.password;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.CommonPasswordList;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.domain.credential.PasswordPolicy;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/**
 * A-04 (and the set-password step of a staff invitation): the link works once; afterwards every
 * existing session is revoked and a lockout is cleared.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class ResetPassword {

  private final EmailTokenRepository emailTokens;
  private final UserRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final PasswordHasher hasher;
  private final CommonPasswordList commonPasswords;
  private final PasswordPolicy passwordPolicy;
  private final OpaqueTokenGenerator tokens;
  private final Clock clock;

  ResetPassword(
      EmailTokenRepository emailTokens,
      UserRepository users,
      RefreshTokenRepository refreshTokens,
      PasswordHasher hasher,
      CommonPasswordList commonPasswords,
      PasswordPolicy passwordPolicy,
      OpaqueTokenGenerator tokens,
      Clock clock) {
    this.emailTokens = emailTokens;
    this.users = users;
    this.refreshTokens = refreshTokens;
    this.hasher = hasher;
    this.commonPasswords = commonPasswords;
    this.passwordPolicy = passwordPolicy;
    this.tokens = tokens;
    this.clock = clock;
  }

  public void execute(String rawToken, String newPassword) {
    Instant now = clock.instant();
    EmailToken token =
        emailTokens
            .findByHash(tokens.hash(rawToken == null ? "" : rawToken))
            .filter(t -> t.type() == EmailTokenType.RESET || t.type() == EmailTokenType.INVITE)
            .orElseThrow(() -> new AuthException(AuthError.TOKEN_INVALID, "Link is not valid"));
    // check the link before the password so a used or expired link is reported as such
    if (token.isUsed()) {
      throw new AuthException(AuthError.TOKEN_INVALID, "Link already used");
    }
    if (token.isExpired(now)) {
      throw new AuthException(AuthError.TOKEN_EXPIRED, "Link expired");
    }
    User user =
        users
            .findById(token.userId())
            .orElseThrow(() -> new AuthException(AuthError.TOKEN_INVALID, "Link is not valid"));
    if (user.status() == UserStatus.SUSPENDED) {
      throw new AuthException(AuthError.ACCOUNT_SUSPENDED, "This account is suspended");
    }
    passwordPolicy.require(newPassword, user.email(), commonPasswords::contains);

    token.use(now);
    user.changePassword(hasher.hash(newPassword));
    user.confirmEmail(now); // the owner just proved control of the mailbox
    user.unlock();
    users.save(user);
    emailTokens.save(token);
    refreshTokens.revokeAllForUser(user.id(), now);
  }
}
