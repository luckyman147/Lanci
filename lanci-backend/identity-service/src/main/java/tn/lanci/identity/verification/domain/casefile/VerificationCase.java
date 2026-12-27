package tn.lanci.identity.verification.domain.casefile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import tn.lanci.identity.verification.domain.casefile.parts.Claim;
import tn.lanci.identity.verification.domain.casefile.parts.Consent;
import tn.lanci.identity.verification.domain.casefile.parts.Decision;
import tn.lanci.identity.verification.domain.cin.SealedCin;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.status.CaseStatus;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** One student's verification (v1.3, 5.7): DRAFT, PENDING, APPROVED or REJECTED, then DRAFT again or EXPIRED. */
public final class VerificationCase {

  public static final int REJECTIONS_BEFORE_SENIOR = 3; // then the next submission goes to a senior reviewer

  private final UUID id;
  private final UUID studentId;
  private CaseStatus status;
  private StudentDetails details;
  private SealedCin cin;
  private Consent consent;
  private int attempt;
  private int rejectionCount;
  private boolean escalated;
  private Instant submittedAt;
  private Decision decision;
  private Claim claim;

  public VerificationCase(UUID id, UUID studentId, CaseStatus status, StudentDetails details,
      SealedCin cin, Consent consent, int attempt, int rejectionCount,
      boolean escalated, Instant submittedAt, Decision decision, Claim claim) {
    this.id = id;
    this.studentId = studentId;
    this.status = status;
    this.details = details;
    this.cin = cin;
    this.consent = consent;
    this.attempt = attempt;
    this.rejectionCount = rejectionCount;
    this.escalated = escalated;
    this.submittedAt = submittedAt;
    this.decision = decision;
    this.claim = claim;
  }

  public static VerificationCase start(UUID id, UUID studentId) {
    return new VerificationCase(id, studentId, CaseStatus.DRAFT, null, null, null, 1, 0, false, null, null, null);
  }

  public UUID id() { return id; }
  public UUID studentId() { return studentId; }
  public CaseStatus status() { return status; }
  public StudentDetails details() { return details; }
  public SealedCin cin() { return cin; }
  public Consent consent() { return consent; }
  public int attempt() { return attempt; }
  public int rejectionCount() { return rejectionCount; }
  public boolean escalated() { return escalated; }
  public Instant submittedAt() { return submittedAt; }
  public Decision decision() { return decision; }
  public Claim claim() { return claim; }

  public Claim activeClaim(Instant now) {
    return claim != null && claim.isActive(now) ? claim : null;
  }

  public void saveDetails(StudentDetails newDetails, SealedCin newCin) {
    require(CaseStatus.DRAFT);
    this.details = newDetails;
    this.cin = newCin;
  }

  public void acceptConsent(String version, Instant now) {
    require(CaseStatus.DRAFT);
    this.consent = new Consent(version, now);
  }

  public void submit(Instant now) {
    require(CaseStatus.DRAFT);
    this.status = CaseStatus.PENDING;
    this.submittedAt = now;
    this.escalated = rejectionCount >= REJECTIONS_BEFORE_SENIOR;
    this.decision = null;
    this.claim = null;
  }

  public void claim(UUID reviewerId, String reviewerName, Instant now) {
    require(CaseStatus.PENDING);
    this.claim = Claim.acquire(activeClaim(now), reviewerId, reviewerName, now);
  }

  public void requireClaimBy(UUID reviewerId, Instant now) { Claim.requireHeldBy(activeClaim(now), reviewerId); }

  public void approve(UUID reviewerId, Instant now) {
    decide(reviewerId, now, CaseStatus.APPROVED, null, null);
  }

  public void reject(UUID reviewerId, RejectReason reason, String note, Instant now) {
    decide(reviewerId, now, CaseStatus.REJECTED, reason, note);
    this.rejectionCount++;
  }

  public void escalate(UUID reviewerId, Instant now) {
    require(CaseStatus.PENDING);
    requireClaimBy(reviewerId, now);
    this.escalated = true;
    this.claim = null;
  }

  public void restart() {
    if (status != CaseStatus.REJECTED && status != CaseStatus.EXPIRED) {
      throw new VerificationException(VerificationError.WRONG_STATE, "Nothing to start again");
    }
    this.status = CaseStatus.DRAFT;
    this.attempt++;
    this.submittedAt = null;
    this.decision = null;
    this.escalated = false;
  }

  public boolean expireIfCardRunOut(LocalDate today) {
    boolean runOut = status == CaseStatus.APPROVED && details != null && !details.cardExpiry().isAfter(today);
    if (runOut) {
      this.status = CaseStatus.EXPIRED;
    }
    return runOut;
  }

  private void decide(UUID reviewerId, Instant now, CaseStatus to, RejectReason reason, String note) {
    require(CaseStatus.PENDING);
    requireClaimBy(reviewerId, now);
    this.status = to;
    this.decision = new Decision(reviewerId, now, reason, note);
    this.claim = null;
    this.escalated = false;
  }

  private void require(CaseStatus expected) {
    if (status != expected) {
      throw new VerificationException(VerificationError.WRONG_STATE, "This case is " + status + ", not " + expected);
    }
  }
}
