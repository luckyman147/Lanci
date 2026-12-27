package tn.lanci.identity.auth.domain.emailtoken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

class EmailTokenTest {

  @Test
  void confirmLinkExpiresAfter24Hours() {
    EmailToken confirm = EmailToken.issue(UUID.randomUUID(), EmailTokenType.CONFIRM, "h", T0);
    assertThat(confirm.isExpired(T0.plus(Duration.ofHours(24)).minusSeconds(1))).isFalse();
    assertThat(confirm.isExpired(T0.plus(Duration.ofHours(24)).plusSeconds(1))).isTrue();
  }

  @Test
  void resetLinkExpiresAfterOneHour() {
    EmailToken reset = EmailToken.issue(UUID.randomUUID(), EmailTokenType.RESET, "h", T0);
    assertThatThrownBy(() -> reset.use(T0.plus(Duration.ofMinutes(61))))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.TOKEN_EXPIRED));
  }

  @Test
  void emailTokenWorksOnlyOnce() {
    EmailToken t = EmailToken.issue(UUID.randomUUID(), EmailTokenType.RESET, "h", T0);
    t.use(T0.plusSeconds(60));
    assertThatThrownBy(() -> t.use(T0.plusSeconds(120)))
        .isInstanceOfSatisfying(AuthException.class,
            e -> assertThat(e.error()).isEqualTo(AuthError.TOKEN_INVALID));
  }

  @Test
  void inviteLinkLasts48Hours() {
    assertThat(EmailTokenType.INVITE.ttl()).isEqualTo(Duration.ofHours(48));
  }
}
