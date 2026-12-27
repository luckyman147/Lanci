package tn.lanci.identity.auth.domain.credential;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

class PasswordPolicyTest {

  private static final EmailAddress EMAIL = EmailAddress.of("yosri@example.tn");
  private final PasswordPolicy policy = PasswordPolicy.DEFAULT;

  @Test
  void passwordNeedsTenCharacters() {
    assertThat(policy.validate("short1!", EMAIL, s -> false)).containsExactly("TOO_SHORT");
    assertThat(policy.validate("correct-horse-battery", EMAIL, s -> false)).isEmpty();
  }

  @Test
  void commonPasswordsAreRefused() {
    assertThat(policy.validate("password12", EMAIL, s -> s.equals("password12"))).contains("COMMON");
  }

  @Test
  void passwordCannotContainTheEmailName() {
    assertThat(policy.validate("xx-yosri-xx-1", EMAIL, s -> false)).contains("CONTAINS_EMAIL");
  }

  @Test
  void veryLongPasswordsAreRefusedToProtectTheHasher() {
    assertThat(policy.validate("a".repeat(200), EMAIL, s -> false)).contains("TOO_LONG");
  }
}
