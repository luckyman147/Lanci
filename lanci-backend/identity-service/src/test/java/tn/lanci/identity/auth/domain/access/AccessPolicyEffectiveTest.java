package tn.lanci.identity.auth.domain.access;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.auth.domain.access.AccessFixtures.catalog;
import static tn.lanci.identity.auth.domain.access.AccessFixtures.override;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.util.List;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.testsupport.TestData;

class AccessPolicyEffectiveTest {

  private final AccessPolicy policy = new AccessPolicy(RoleConflictPolicy.DEFAULT);

  @Test
  void effectivePermissionsAreRolesPlusGrantsMinusDenies() {
    User support = TestData.staff(Role.SUPPORT, T0);
    var overrides = List.of(
        override(support, "user:suspend", OverrideEffect.DENY, null),
        override(support, "user:read", OverrideEffect.GRANT, T0.plusSeconds(60)));

    EffectivePermissions eff = policy.effectivePermissions(support, catalog(), overrides, T0);

    assertThat(eff.codes()).containsExactly("user:read");
  }

  @Test
  void denyBeatsGrant() {
    User reviewer = TestData.staff(Role.REVIEWER, T0);
    var grantThenDeny = List.of(
        override(reviewer, "user:suspend", OverrideEffect.GRANT, T0.plusSeconds(600)),
        override(reviewer, "user:suspend", OverrideEffect.DENY, null));

    assertThat(policy.effectivePermissions(reviewer, catalog(), grantThenDeny, T0).has("user:suspend"))
        .isFalse();
  }

  @Test
  void expiredGrantIsIgnored() {
    User reviewer = TestData.staff(Role.REVIEWER, T0);
    var grant = List.of(override(reviewer, "user:suspend", OverrideEffect.GRANT, T0.plusSeconds(60)));

    assertThat(policy.effectivePermissions(reviewer, catalog(), grant, T0.plusSeconds(30))
        .has("user:suspend")).isTrue();
    assertThat(policy.effectivePermissions(reviewer, catalog(), grant, T0.plusSeconds(61))
        .has("user:suspend")).isFalse();
  }

  @Test
  void sealedPermissionNeverComesFromAnOverrideEvenIfOneIsStored() {
    User support = TestData.staff(Role.SUPPORT, T0);
    var sneaky = List.of(
        override(support, "identity:document:open", OverrideEffect.GRANT, T0.plusSeconds(60)));

    assertThat(policy.effectivePermissions(support, catalog(), sneaky, T0).has("identity:document:open"))
        .isFalse();
  }

  @Test
  void nonActiveAccountsHaveNoPermissions() {
    User support = TestData.staff(Role.SUPPORT, T0);
    support.suspend();
    assertThat(policy.effectivePermissions(support, catalog(), List.of(), T0).codes()).isEmpty();
    User pending = TestData.student(T0);
    assertThat(policy.effectivePermissions(pending, catalog(), List.of(), T0).codes()).isEmpty();
  }
}
