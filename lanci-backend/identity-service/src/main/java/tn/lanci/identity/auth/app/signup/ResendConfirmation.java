package tn.lanci.identity.auth.app.signup;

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

/** Sends a new confirmation link. Always answers the same, so it cannot be used to find accounts. */
@Service
@Transactional
public class ResendConfirmation {

  private final UserRepository users;
  private final EmailTokenRepository emailTokens;
  private final OpaqueTokenGenerator tokens;
  private final Outbox outbox;
  private final Clock clock;

  ResendConfirmation(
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
    if (user == null || user.status() != UserStatus.PENDING_EMAIL || user.passwordHash() == null) {
      return;
    }
    Instant now = clock.instant();
    emailTokens.invalidateOpen(user.id(), EmailTokenType.CONFIRM, now);
    RawToken token = tokens.newToken();
    emailTokens.save(EmailToken.issue(user.id(), EmailTokenType.CONFIRM, token.hash(), now));
    outbox.append(
        "user.confirmation-resent",
        Map.of(
            "userId", user.id().toString(),
            "email", user.email().value(),
            "firstName", user.profile().firstName(),
            "locale", user.profile().locale()),
        Map.of("token", token.value()));
  }
}
