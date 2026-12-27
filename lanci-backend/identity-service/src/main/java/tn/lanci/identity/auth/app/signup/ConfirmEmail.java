package tn.lanci.identity.auth.app.signup;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;

/** A-02: confirm the email address from the link (valid 24 hours, one use). */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class ConfirmEmail {

  private final EmailTokenRepository emailTokens;
  private final UserRepository users;
  private final OpaqueTokenGenerator tokens;
  private final Clock clock;

  ConfirmEmail(
      EmailTokenRepository emailTokens, UserRepository users, OpaqueTokenGenerator tokens, Clock clock) {
    this.emailTokens = emailTokens;
    this.users = users;
    this.tokens = tokens;
    this.clock = clock;
  }

  public void execute(String rawToken) {
    Instant now = clock.instant();
    EmailToken token =
        emailTokens
            .findByHash(tokens.hash(rawToken == null ? "" : rawToken))
            .filter(t -> t.type() == EmailTokenType.CONFIRM)
            .orElseThrow(() -> new AuthException(AuthError.TOKEN_INVALID, "Link is not valid"));
    token.use(now);
    User user =
        users
            .findById(token.userId())
            .orElseThrow(() -> new AuthException(AuthError.TOKEN_INVALID, "Link is not valid"));
    user.confirmEmail(now);
    users.save(user);
    emailTokens.save(token);
  }
}
