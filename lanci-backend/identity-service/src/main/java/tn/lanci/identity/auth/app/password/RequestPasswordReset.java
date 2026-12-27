package tn.lanci.identity.auth.app.password;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.UserStatus;
import tn.lanci.platform.outbox.Outbox;

/** A-04: send a reset link (valid 1 hour, one use). Same answer whether or not the account exists. */
@Service
@Transactional
public class RequestPasswordReset {

  private final UserRepository users;
  private final EmailTokenRepository emailTokens;
  private final OpaqueTokenGenerator tokens;
  private final Outbox outbox;
  private final Clock clock;

  RequestPasswordReset(
      UserRepository users,
      EmailTokenRepository emailTokens,
      OpaqueTokenGenerator tokens,
      Outbox outbox,
      Clock clock) {
    this.users = users;
    this.emailTokens = emailTokens;
    this.tokens = tokens;
    this.outbox = outbox;
    this.clock = clock;
  }

  public void execute(String rawEmail) {
    EmailAddress email;
    try {
      email = EmailAddress.of(rawEmail);
    } catch (AuthException e) {
      return;
    }
    User user = users.findByEmail(email).orElse(null);
    if (user == null || user.status() == UserStatus.SUSPENDED) {
      return;
    }
    Instant now = clock.instant();
    emailTokens.invalidateOpen(user.id(), EmailTokenType.RESET, now);
    RawToken token = tokens.newToken();
    emailTokens.save(EmailToken.issue(user.id(), EmailTokenType.RESET, token.hash(), now));
    outbox.append(
        "user.password-reset-requested",
        Map.of(
            "userId", user.id().toString(),
            "email", user.email().value(),
            "firstName", user.profile().firstName(),
            "locale", user.profile().locale()),
        Map.of("token", token.value()));
  }
}
