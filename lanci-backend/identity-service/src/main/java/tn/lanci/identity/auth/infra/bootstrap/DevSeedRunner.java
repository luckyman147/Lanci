package tn.lanci.identity.auth.infra.bootstrap;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;

/**
 * Development only (profile dev): one confirmed account per role, so every role can be tried
 * without sending an email. Team accounts still enrol their authenticator app at first sign-in.
 */
@Component
@Profile("dev")
public class DevSeedRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(DevSeedRunner.class);

  private final UserRepository users;
  private final PasswordHasher hasher;
  private final Clock clock;
  private final String password;

  DevSeedRunner(UserRepository users, PasswordHasher hasher, Clock clock,
      @Value("${lanci.dev-seed.password:dev-password-123}") String password) {
    this.users = users;
    this.hasher = hasher;
    this.clock = clock;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments args) {
    Instant now = clock.instant();
    for (Role role : Role.values()) {
      EmailAddress email = EmailAddress.of(role.name().toLowerCase().replace('_', '-') + "@dev.lanci.tn");
      if (!users.existsByEmail(email)) {
        users.save(create(role, email, now));
      }
    }
    LOG.warn("Development accounts are available (one per role)");
  }

  private User create(Role role, EmailAddress email, Instant now) {
    UUID id = UUID.randomUUID();
    String hash = hasher.hash(password);
    User user = role.isSelfService()
        ? UserFactory.register(id, email, "Dev", role.name(), "fr", hash, role,
            new TermsConsent("dev", now), now)
        : UserFactory.inviteStaff(id, email, "Dev", role.name(), "fr", Set.of(role),
            RoleConflictPolicy.DEFAULT, now);
    user.changePassword(hash);
    user.confirmEmail(now);
    return user;
  }
}
