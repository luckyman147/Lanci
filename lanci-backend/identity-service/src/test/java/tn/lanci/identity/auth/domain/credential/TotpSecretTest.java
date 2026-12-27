package tn.lanci.identity.auth.domain.credential;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TotpSecretTest {

  @Test
  void totpCodeCannotBeReplayedInTheSameStep() {
    TotpSecret s = new TotpSecret(UUID.randomUUID(), "enc", "k1", T0, 100);
    assertThat(s.acceptStep(101)).isTrue();
    assertThat(s.acceptStep(101)).isFalse();
    assertThat(s.acceptStep(100)).isFalse();
  }

  @Test
  void replacingTheSecretRequiresConfirmingAgain() {
    TotpSecret s = new TotpSecret(UUID.randomUUID(), "enc", "k1", T0, 100);
    s.replaceSecret("new");
    assertThat(s.isConfirmed()).isFalse();
    assertThat(s.lastUsedStep()).isZero();
  }
}
