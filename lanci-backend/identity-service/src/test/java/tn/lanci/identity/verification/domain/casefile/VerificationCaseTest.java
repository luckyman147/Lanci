package tn.lanci.identity.verification.domain.casefile;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.T0;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.assertError;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.draft;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.pending;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.status.CaseStatus;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** The life of a case: draft, submitted, locked, sent again, expired. Claims have their own test. */
class VerificationCaseTest {

  private final UUID reviewer = UUID.randomUUID();

  @Test
  void aNewCaseIsADraftOnItsFirstAttempt() {
    var c = VerificationCase.start(UUID.randomUUID(), UUID.randomUUID());
    assertThat(c.status()).isEqualTo(CaseStatus.DRAFT);
    assertThat(c.attempt()).isEqualTo(1);
  }

  @Test
  void submittingMakesItPendingAndNotEscalated() {
    var c = pending();
    assertThat(c.status()).isEqualTo(CaseStatus.PENDING);
    assertThat(c.submittedAt()).isEqualTo(T0);
    assertThat(c.escalated()).isFalse();
  }

  @Test
  void detailsCannotChangeOnceSubmitted() {
    var c = pending();
    assertError(() -> c.saveDetails(c.details(), c.cin()), VerificationError.WRONG_STATE);
    assertError(() -> c.acceptConsent("1.0", T0), VerificationError.WRONG_STATE);
  }

  @Test
  void afterThreeRefusalsTheNextSubmissionGoesToASeniorReviewer() {
    var c = pending();
    for (int i = 0; i < VerificationCase.REJECTIONS_BEFORE_SENIOR; i++) {
      c.claim(reviewer, "Sana A.", T0);
      c.reject(reviewer, RejectReason.UNREADABLE, null, T0);
      c.restart();
      assertThat(c.attempt()).isEqualTo(i + 2);
      c.submit(T0);
    }
    assertThat(c.escalated()).isTrue();
  }

  @Test
  void onlyARefusedOrExpiredCaseCanStartAgain() {
    assertError(() -> draft().restart(), VerificationError.WRONG_STATE);
    assertError(() -> pending().restart(), VerificationError.WRONG_STATE);
  }

  @Test
  void anApprovedCaseExpiresWhenTheCardRunsOut() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    c.approve(reviewer, T0);
    assertThat(c.expireIfCardRunOut(LocalDate.of(2027, 9, 29))).isFalse();
    assertThat(c.expireIfCardRunOut(LocalDate.of(2027, 9, 30))).isTrue();
    assertThat(c.status()).isEqualTo(CaseStatus.EXPIRED);
    c.restart();
    assertThat(c.status()).isEqualTo(CaseStatus.DRAFT);
  }

  @Test
  void aPendingCaseNeverExpires() {
    assertThat(pending().expireIfCardRunOut(LocalDate.of(2030, 1, 1))).isFalse();
  }
}
