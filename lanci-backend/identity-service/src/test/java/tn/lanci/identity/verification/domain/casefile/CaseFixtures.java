package tn.lanci.identity.verification.domain.casefile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tn.lanci.identity.verification.domain.cin.SealedCin;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** Cases in a given state, and one assertion for the error a rule raises. */
final class CaseFixtures {

  static final Instant T0 = Instant.parse("2026-12-14T09:30:00Z");

  private CaseFixtures() {}

  static VerificationCase draft() {
    var c = VerificationCase.start(UUID.randomUUID(), UUID.randomUUID());
    c.saveDetails(new StudentDetails("A B", "01234567", LocalDate.of(2005, 1, 1), "+21620123456", "S", "F", "N",
        "2026/2027", LocalDate.of(2027, 9, 30)), new SealedCin("v1:x", "hash", "4567"));
    return c;
  }

  static VerificationCase pending() {
    var c = draft();
    c.submit(T0);
    return c;
  }

  static void assertError(Runnable action, VerificationError error) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(VerificationException.class,
        e -> assertThat(e.error()).isEqualTo(error));
  }
}
