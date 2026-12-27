package tn.lanci.identity.verification.domain.casefile;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.T0;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.assertError;
import static tn.lanci.identity.verification.domain.casefile.CaseFixtures.pending;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.status.CaseStatus;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** Claims and decisions: who holds a case, and what only the holder may do. */
class VerificationCaseClaimTest {

  private final UUID reviewer = UUID.randomUUID();
  private final UUID other = UUID.randomUUID();

  @Test
  void aClaimLastsFifteenMinutesAndExcludesOthers() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    assertError(() -> c.claim(other, "Other", T0.plus(Duration.ofMinutes(14))), VerificationError.CASE_CLAIMED);
    c.claim(other, "Other", T0.plus(Duration.ofMinutes(15)));
    assertThat(c.claim().reviewerId()).isEqualTo(other);
  }

  @Test
  void theSameReviewerCanRenewTheClaim() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    c.claim(reviewer, "Sana A.", T0.plus(Duration.ofMinutes(10)));
    assertThat(c.claim().until()).isEqualTo(T0.plus(Duration.ofMinutes(25)));
  }

  @Test
  void nobodyCanDecideWithoutAnActiveClaim() {
    var c = pending();
    assertError(() -> c.approve(reviewer, T0), VerificationError.CLAIM_REQUIRED);
    c.claim(reviewer, "Sana A.", T0);
    assertError(() -> c.approve(other, T0), VerificationError.CLAIM_REQUIRED);
    assertError(() -> c.approve(reviewer, T0.plus(Duration.ofMinutes(16))), VerificationError.CLAIM_REQUIRED);
  }

  @Test
  void approvingEndsTheClaimAndKeepsTheDecision() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    c.approve(reviewer, T0.plusSeconds(60));
    assertThat(c.status()).isEqualTo(CaseStatus.APPROVED);
    assertThat(c.claim()).isNull();
    assertThat(c.decision().reviewerId()).isEqualTo(reviewer);
  }

  @Test
  void rejectingCountsTheRefusalAndStoresTheReason() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    c.reject(reviewer, RejectReason.EXPIRED_CARD, "2025/2026", T0);
    assertThat(c.status()).isEqualTo(CaseStatus.REJECTED);
    assertThat(c.rejectionCount()).isEqualTo(1);
    assertThat(c.decision().reason()).isEqualTo(RejectReason.EXPIRED_CARD);
  }

  @Test
  void escalatingKeepsItPendingAndReleasesTheClaim() {
    var c = pending();
    c.claim(reviewer, "Sana A.", T0);
    c.escalate(reviewer, T0);
    assertThat(c.status()).isEqualTo(CaseStatus.PENDING);
    assertThat(c.escalated()).isTrue();
    assertThat(c.claim()).isNull();
  }
}
