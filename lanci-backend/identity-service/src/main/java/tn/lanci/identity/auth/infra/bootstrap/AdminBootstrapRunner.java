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
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.CommonPasswordList;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.domain.credential.PasswordPolicy;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

/**
 * Creates the first SUPER_ADMIN when none exists, from two settings in the secret store. The
 * account must still enrol its authenticator app at the first sign-in.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrapRunner.class);

  private final UserRepository users;
  private final PasswordHasher hasher;
  private final CommonPasswordList common;
  private final PasswordPolicy passwordPolicy;
  private final Clock clock;
  private final String email;
  private final String password;

  AdminBootstrapRunner(UserRepository users, PasswordHasher hasher, CommonPasswordList common,
      PasswordPolicy passwordPolicy, Clock clock,
      @Value("${lanci.bootstrap.superadmin-email:}") String email,
      @Value("${lanci.bootstrap.superadmin-password:}") String password) {
    this.users = users;
    this.hasher = hasher;
    this.common = common;
    this.passwordPolicy = passwordPolicy;
    this.clock = clock;
    this.email = email;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (email.isBlank() || password.isBlank() || users.anyWithRole(Role.SUPER_ADMIN)) {
      return;
    }
    Instant now = clock.instant();
    EmailAddress address = EmailAddress.of(email);
    passwordPolicy.require(password, address, common::contains);
    User admin = UserFactory.inviteStaff(UUID.randomUUID(), address, "Super", "Admin", "fr",
        Set.of(Role.SUPER_ADMIN), RoleConflictPolicy.DEFAULT, now);
    admin.changePassword(hasher.hash(password));
    admin.confirmEmail(now);
    users.save(admin);
    LOG.info("Created the first super-admin account");
  }
}
