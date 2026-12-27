package tn.lanci.identity.auth.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.credential.LockoutPolicy;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.profile.Profile;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.identity.auth.domain.user.value.UserStatus;
import tn.lanci.identity.auth.testsupport.TestData;

class UserTest {

  @Test
  void registerCreatesPendingUserWithItsProfileInTheSameAggregate() {
    User u = TestData.student(T0);

    assertThat(u.status()).isEqualTo(UserStatus.PENDING_EMAIL);
    assertThat(u.email().value()).isEqualTo("yosri@example.tn");
    assertThat(u.profile().userId()).isEqualTo(u.id());
    assertThat(u.profile().displayName()).isEqualTo("Yosri B.");
    assertThat(u.profile().locale()).isEqualTo("fr");
    assertThat(u.terms().version()).isEqualTo("2026-12");
  }

  @Test
  void registerRefusesStaffRolesAndMissingTerms() {
    EmailAddress email = EmailAddress.of("a@b.tn");
    assertThatThrownBy(() -> UserFactory.register(UUID.randomUUID(), email, "A", "B", "fr", "h",
            Role.ADMIN, new TermsConsent("v1", T0), T0))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.ROLE_NOT_ALLOWED));
    assertThatThrownBy(() -> UserFactory.register(UUID.randomUUID(), email, "A", "B", "fr", "h",
            Role.STUDENT, null, T0))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.TERMS_NOT_ACCEPTED));
  }

  @Test
  void profileRejectsBadLocaleAndBlankNames() {
    assertThatThrownBy(() -> Profile.create(UUID.randomUUID(), "A", "B", "de", T0))
        .isInstanceOf(AuthException.class);
    assertThatThrownBy(() -> Profile.create(UUID.randomUUID(), " ", "B", "fr", T0))
        .isInstanceOf(AuthException.class);
  }

  @Test
  void confirmEmailActivatesOnlyPendingUsers() {
    User u = TestData.student(T0);
    u.confirmEmail(T0.plusSeconds(5));
    assertThat(u.status()).isEqualTo(UserStatus.ACTIVE);
    assertThat(u.emailVerifiedAt()).isEqualTo(T0.plusSeconds(5));

    u.suspend();
    u.confirmEmail(T0.plusSeconds(10));
    assertThat(u.status()).isEqualTo(UserStatus.SUSPENDED);
  }

  @Test
  void lockExpiresAfterFifteenMinutesWithTheInjectedClock() {
    User u = TestData.student(T0);
    var lockedUntil = T0.plus(LockoutPolicy.DEFAULT.lockDuration());
    User locked = UserFactory.restore(u.id(), u.email(), u.profile(), "h", UserStatus.LOCKED,
        u.roles(), 0, T0, 5, lockedUntil, u.terms(), T0);

    assertThat(locked.isLocked(lockedUntil.minusSeconds(1))).isTrue();
    assertThat(locked.isLocked(lockedUntil)).isFalse();

    locked.clearExpiredLock(lockedUntil.plusSeconds(1));
    assertThat(locked.status()).isEqualTo(UserStatus.ACTIVE);
    assertThat(locked.failedAttempts()).isZero();
  }

  @Test
  void lockoutPolicyCountsAttemptsLeft() {
    assertThat(LockoutPolicy.DEFAULT.attemptsLeft(2)).isEqualTo(3);
    assertThat(LockoutPolicy.DEFAULT.attemptsLeft(5)).isZero();
    assertThat(LockoutPolicy.DEFAULT.lockDuration()).isEqualTo(Duration.ofMinutes(15));
  }
}
