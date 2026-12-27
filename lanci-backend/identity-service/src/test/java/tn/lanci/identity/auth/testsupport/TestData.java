package tn.lanci.identity.auth.testsupport;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;

/** Ready-made users and a fixed start time for tests. */
public final class TestData {

  public static final Instant T0 = Instant.parse("2026-12-14T09:00:00Z");

  private TestData() {}

  public static User student(Instant now) {
    return UserFactory.register(UUID.randomUUID(), EmailAddress.of("Yosri@Example.tn"), "Yosri",
        "Ben Salah", "fr", "hash", Role.STUDENT, new TermsConsent("2026-12", now), now);
  }

  /** An ACTIVE staff account with one role. */
  public static User staff(Role role, Instant now) {
    User user = UserFactory.inviteStaff(UUID.randomUUID(),
        EmailAddress.of(role.name().toLowerCase() + "@lanci.tn"), "Sana", "Amri", "fr",
        Set.of(role), RoleConflictPolicy.DEFAULT, now);
    user.confirmEmail(now);
    return user;
  }
}
