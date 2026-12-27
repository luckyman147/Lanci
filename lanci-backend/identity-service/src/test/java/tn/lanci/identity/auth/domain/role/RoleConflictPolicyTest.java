package tn.lanci.identity.auth.domain.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

class RoleConflictPolicyTest {

  private final RoleConflictPolicy policy = RoleConflictPolicy.DEFAULT;

  @ParameterizedTest
  @EnumSource(Role.class)
  void everyRolePairIsCheckedBySeparationOfDuties(Role a) {
    for (Role b : Role.values()) {
      assertThat(policy.conflictsWith(a, b)).as("%s vs %s", a, b).isEqualTo(expected(a, b));
    }
  }

  @Test
  void reviewerCannotAlsoBeAdmin() {
    assertThatThrownBy(() -> policy.check(Set.of(Role.REVIEWER, Role.ADMIN)))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.ROLE_CONFLICT));
  }

  @Test
  void adminAndSupportMayCoexist() {
    policy.check(Set.of(Role.SUPPORT, Role.ADMIN));
  }

  /** The rule written out independently of the implementation. */
  private static boolean expected(Role a, Role b) {
    if (a == b) {
      return false;
    }
    if (a.isSelfService() || b.isSelfService()) {
      return true;
    }
    return (a == Role.REVIEWER) != (b == Role.REVIEWER);
  }
}
