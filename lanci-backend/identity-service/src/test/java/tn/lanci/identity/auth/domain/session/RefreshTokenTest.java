package tn.lanci.identity.auth.domain.session;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefreshTokenTest {

  @Test
  void rotationKeepsTheFamilyAndGraceWindowIsTenSeconds() {
    RefreshToken first = RefreshToken.startFamily(UUID.randomUUID(), ClientApp.WEB, "h1", T0);
    assertThat(first.isActive(T0)).isTrue();
    assertThat(first.expiresAt()).isEqualTo(T0.plus(Duration.ofDays(7)));

    RefreshToken second = first.successor("h2", T0.plusSeconds(60));
    first.markRotated(T0.plusSeconds(60));

    assertThat(second.familyId()).isEqualTo(first.familyId());
    assertThat(first.isActive(T0.plusSeconds(61))).isFalse();
    assertThat(first.isWithinGrace(T0.plusSeconds(69), SessionPolicy.ROTATION_GRACE)).isTrue();
    assertThat(first.isWithinGrace(T0.plusSeconds(71), SessionPolicy.ROTATION_GRACE)).isFalse();
  }

  @Test
  void mobileSessionsLast30Days() {
    RefreshToken mobile = RefreshToken.startFamily(UUID.randomUUID(), ClientApp.MOBILE, "h", T0);
    assertThat(mobile.expiresAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
  }

  @Test
  void backOfficeSessionsAreCappedAtEightHours() {
    RefreshToken bo = RefreshToken.startFamily(UUID.randomUUID(), ClientApp.BACKOFFICE, "h", T0);
    assertThat(bo.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(30)));
    assertThat(bo.familyExpiresAt()).isEqualTo(T0.plus(Duration.ofHours(8)));

    RefreshToken late = bo.successor("h2", T0.plus(Duration.ofHours(7)).plus(Duration.ofMinutes(50)));
    assertThat(late.expiresAt()).isEqualTo(T0.plus(Duration.ofHours(8)));
  }

  @Test
  void aRevokedTokenIsNeverActive() {
    RefreshToken t = RefreshToken.startFamily(UUID.randomUUID(), ClientApp.WEB, "h", T0);
    t.revoke(T0.plusSeconds(1));
    assertThat(t.isActive(T0.plusSeconds(2))).isFalse();
    assertThat(t.isRevoked()).isTrue();
  }
}
