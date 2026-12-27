package tn.lanci.identity.auth.domain.user.value;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.error.AuthException;

class EmailAddressTest {

  @Test
  void emailIsNormalisedAndValidated() {
    assertThat(EmailAddress.of("  Yosri@Example.TN ").value()).isEqualTo("yosri@example.tn");
    assertThatThrownBy(() -> EmailAddress.of("not-an-email")).isInstanceOf(AuthException.class);
    assertThatThrownBy(() -> EmailAddress.of("a@b")).isInstanceOf(AuthException.class);
    assertThatThrownBy(() -> EmailAddress.of(null)).isInstanceOf(AuthException.class);
  }

  @Test
  void localPartIsTheTextBeforeTheAt() {
    assertThat(EmailAddress.of("yosri@example.tn").localPart()).isEqualTo("yosri");
  }
}
