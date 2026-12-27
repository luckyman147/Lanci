package tn.lanci.identity.auth.domain.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tn.lanci.identity.auth.domain.access.AccessFixtures.catalog;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.testsupport.TestData;

class AccessPolicyGuardRailsTest {

  private final AccessPolicy policy = new AccessPolicy(RoleConflictPolicy.DEFAULT);
  private final User actor = TestData.staff(Role.SUPER_ADMIN, T0);
  private final User target = TestData.staff(Role.SUPPORT, T0);

  private void override(String code, OverrideEffect effect, String reason, Instant expires,
      Set<String> actorHolds) {
    policy.assertCanOverride(actor, target, code, effect, reason, expires,
        new EffectivePermissions(actorHolds), catalog(), T0);
  }

  private static void assertError(Runnable call, AuthError expected) {
    assertThatThrownBy(call::run).isInstanceOfSatisfying(AuthException.class,
        e -> assertThat(e.error()).isEqualTo(expected));
  }

  @Test
  void grantingASealedPermissionIsRefused() {
    assertError(() -> override("identity:document:open", OverrideEffect.GRANT, "r",
        T0.plusSeconds(60), Set.of("identity:document:open")), AuthError.SEALED_PERMISSION);
  }

  @Test
  void cannotGrantWhatYouDoNotHold() {
    assertError(() -> override("user:suspend", OverrideEffect.GRANT, "r", T0.plusSeconds(60),
        Set.of("user:read")), AuthError.ESCALATION_DENIED);
  }

  @Test
  void grantMustExpireWithinThirtyDays() {
    assertError(() -> override("user:read", OverrideEffect.GRANT, "r",
        T0.plus(Duration.ofDays(31)), Set.of("user:read")), AuthError.VALIDATION_FAILED);
    override("user:read", OverrideEffect.GRANT, "cover shift", T0.plus(Duration.ofDays(30)),
        Set.of("user:read"));
  }

  @Test
  void aReasonIsAlwaysRequiredButADenyNeedsNoExpiry() {
    assertError(() -> override("user:read", OverrideEffect.DENY, " ", null, Set.of()),
        AuthError.VALIDATION_FAILED);
    override("user:suspend", OverrideEffect.DENY, "under review", null, Set.of());
  }

  @Test
  void selfModificationIsRefused() {
    assertError(() -> policy.assertCanChangeRoles(actor, actor, Set.of(Role.SUPER_ADMIN), 1),
        AuthError.ESCALATION_DENIED);
    assertError(() -> policy.assertCanOverride(actor, actor, "user:read", OverrideEffect.DENY, "r",
        null, EffectivePermissions.NONE, catalog(), T0), AuthError.ESCALATION_DENIED);
  }

  @Test
  void lastSuperAdminCannotLoseTheRoleOrBeSuspended() {
    User only = TestData.staff(Role.SUPER_ADMIN, T0);

    assertError(() -> policy.assertCanChangeRoles(actor, only, Set.of(Role.ADMIN), 0),
        AuthError.LAST_SUPER_ADMIN);
    assertError(() -> policy.assertCanSuspend(actor, only, 0), AuthError.LAST_SUPER_ADMIN);

    policy.assertCanChangeRoles(actor, only, Set.of(Role.ADMIN), 1);
    policy.assertCanSuspend(actor, only, 1);
  }
}
