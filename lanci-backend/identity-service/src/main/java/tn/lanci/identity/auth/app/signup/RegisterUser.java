package tn.lanci.identity.auth.app.signup;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.RegisterCommand;
import tn.lanci.identity.auth.app.AuthModels.RegisterResult;
import tn.lanci.identity.auth.app.config.AuthProperties;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.CommonPasswordList;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.domain.credential.PasswordPolicy;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.platform.outbox.Outbox;

/** A-01: create an account (student or business) and send the confirmation link. */
@Service
@Transactional
public class RegisterUser {

  private final UserRepository users;
  private final EmailTokenRepository emailTokens;
  private final PasswordHasher hasher;
  private final CommonPasswordList commonPasswords;
  private final PasswordPolicy passwordPolicy;
  private final OpaqueTokenGenerator tokens;
  private final Outbox outbox;
  private final AuthProperties props;
  private final Clock clock;

  RegisterUser(
      UserRepository users,
      EmailTokenRepository emailTokens,
      PasswordHasher hasher,
      CommonPasswordList commonPasswords,
      PasswordPolicy passwordPolicy,
      OpaqueTokenGenerator tokens,
      Outbox outbox,
      AuthProperties props,
      Clock clock) {
    this.users = users;
    this.emailTokens = emailTokens;
    this.hasher = hasher;
    this.commonPasswords = commonPasswords;
    this.passwordPolicy = passwordPolicy;
    this.tokens = tokens;
    this.outbox = outbox;
    this.props = props;
    this.clock = clock;
  }

  public RegisterResult execute(RegisterCommand cmd) {
    Instant now = clock.instant();
    if (!cmd.termsAccepted()) {
      throw new AuthException(AuthError.TERMS_NOT_ACCEPTED, "The terms must be accepted");
    }
    EmailAddress email = EmailAddress.of(cmd.email());
    passwordPolicy.require(cmd.password(), email, commonPasswords::contains);
    if (users.existsByEmail(email)) {
      throw emailUsed();
    }
    UUID id = UUID.randomUUID();
    User user =
        UserFactory.register(
            id,
            email,
            cmd.firstName(),
            cmd.lastName(),
            cmd.locale(),
            hasher.hash(cmd.password()),
            cmd.role(),
            new TermsConsent(cmd.termsVersion() == null ? props.termsCurrentVersion() : cmd.termsVersion(), now),
            now);
    try {
      users.save(user);
    } catch (DuplicateKeyException e) {
      throw emailUsed();
    }
    RawToken token = tokens.newToken();
    emailTokens.save(EmailToken.issue(id, EmailTokenType.CONFIRM, token.hash(), now));
    outbox.append(
        "user.registered",
        Map.of(
            "userId", id.toString(),
            "email", email.value(),
            "firstName", user.profile().firstName(),
            "locale", user.profile().locale()),
        Map.of("token", token.value()));
    return new RegisterResult(id, user.status().name());
  }

  private static AuthException emailUsed() {
    return new AuthException(
        AuthError.EMAIL_ALREADY_USED,
        "This email is already used",
        Map.of(),
        java.util.List.of(new AuthException.FieldIssue("email", "EMAIL_ALREADY_USED")));
  }
}
