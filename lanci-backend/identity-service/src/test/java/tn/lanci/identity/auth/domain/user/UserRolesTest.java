package tn.lanci.identity.auth.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.util.Set;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.testsupport.TestData;

class UserRolesTest {

  @Test
  void studentsUseWebAndPhoneStaffUseBackOfficeAndWebNeverPhone() {
    User student = TestData.student(T0);
    User reviewer = TestData.staff(Role.REVIEWER, T0);

    assertThat(student.canUse(ClientApp.WEB)).isTrue();
    assertThat(student.canUse(ClientApp.MOBILE)).isTrue();
    assertThat(student.canUse(ClientApp.BACKOFFICE)).isFalse();
    assertThat(reviewer.canUse(ClientApp.BACKOFFICE)).isTrue();
    assertThat(reviewer.canUse(ClientApp.WEB)).isTrue(); // always with the authenticator code and the short team session
    assertThat(reviewer.canUse(ClientApp.MOBILE)).isFalse();
    assertThat(reviewer.requiresMfa()).isTrue();
  }

  @Test
  void rolesCannotCrossBetweenSelfServiceAndStaff() {
    User student = TestData.student(T0);
    assertThatThrownBy(() -> student.setRoles(Set.of(Role.REVIEWER), RoleConflictPolicy.DEFAULT))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.ROLE_CONFLICT));
  }

  @Test
  void roleChangeBumpsAuthzVersion() {
    User support = TestData.staff(Role.SUPPORT, T0);
    long before = support.authzVersion();
    support.setRoles(Set.of(Role.ADMIN), RoleConflictPolicy.DEFAULT);
    assertThat(support.authzVersion()).isEqualTo(before + 1);
    assertThat(support.roles()).containsExactly(Role.ADMIN);
  }
}
