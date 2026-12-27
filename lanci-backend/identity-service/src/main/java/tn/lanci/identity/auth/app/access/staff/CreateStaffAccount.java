package tn.lanci.identity.auth.app.access.staff;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.CreateStaffCommand;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.support.AccessChangeRecorder;
import tn.lanci.identity.auth.app.access.support.ActorGuard;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.platform.outbox.Outbox;
import tn.lanci.platform.security.permission.Permissions;

/** Staff accounts exist only by invitation: the admin never chooses a password. */
@Service
@Transactional
public class CreateStaffAccount {

  private final ActorGuard guard;
  private final UserRepository users;
  private final EmailTokenRepository emailTokens;
  private final OpaqueTokenGenerator tokens;
  private final RoleConflictPolicy conflicts;
  private final AccessChangeRecorder recorder;
  private final Outbox outbox;
  private final Clock clock;

  CreateStaffAccount(ActorGuard guard, UserRepository users, EmailTokenRepository emailTokens,
      OpaqueTokenGenerator tokens, RoleConflictPolicy conflicts, AccessChangeRecorder recorder,
      Outbox outbox, Clock clock) {
    this.guard = guard;
    this.users = users;
    this.emailTokens = emailTokens;
    this.tokens = tokens;
    this.conflicts = conflicts;
    this.recorder = recorder;
    this.outbox = outbox;
    this.clock = clock;
  }

  public UserView execute(UUID actorId, CreateStaffCommand cmd) {
    Instant now = clock.instant();
    User actor = guard.require(actorId, Permissions.TEAM_MANAGE);
    EmailAddress email = EmailAddress.of(cmd.email());
    if (users.existsByEmail(email)) {
      throw new AuthException(AuthError.EMAIL_ALREADY_USED, "This email is already used");
    }
    String locale = cmd.locale() == null ? "fr" : cmd.locale();
    User user = UserFactory.inviteStaff(UUID.randomUUID(), email, cmd.firstName(), cmd.lastName(),
        locale, cmd.roles(), conflicts, now);
    users.save(user);
    RawToken token = tokens.newToken();
    emailTokens.save(EmailToken.issue(user.id(), EmailTokenType.INVITE, token.hash(), now));
    outbox.append("user.staff-invited",
        Map.of("userId", user.id().toString(), "email", email.value(),
            "firstName", user.profile().firstName(), "locale", locale),
        Map.of("token", token.value()));
    recorder.record(actor, user, AuthzAction.STAFF_CREATED,
        Map.of("roles", cmd.roles().stream().map(Role::name).sorted().toList()));
    return UserView.of(user, EffectivePermissions.NONE, true);
  }
}
