package tn.lanci.identity.company;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** One company's verification: details, consent, and the reviewer's decision. Moves DRAFT, PENDING, then APPROVED or REJECTED. */
final class CompanyCase {

  enum Status { DRAFT, PENDING, APPROVED, REJECTED }

  /** A verification holds for a year. */
  static final Duration VALIDITY = Duration.ofDays(365);

  final UUID id;
  final UUID ownerId;
  Status status;
  CompanyRules.Details details;
  String consentVersion;
  Instant consentAt;
  int attempt;
  Instant submittedAt;
  Instant decidedAt;
  UUID decidedBy;
  String rejectReason;
  String reviewerNote;
  Instant validUntil;
  final Instant createdAt;

  CompanyCase(UUID id, UUID ownerId, Status status, CompanyRules.Details details, String consentVersion,
      Instant consentAt, int attempt, Instant submittedAt, Instant decidedAt, UUID decidedBy, String rejectReason,
      String reviewerNote, Instant validUntil, Instant createdAt) {
    this.id = id;
    this.ownerId = ownerId;
    this.status = status;
    this.details = details;
    this.consentVersion = consentVersion;
    this.consentAt = consentAt;
    this.attempt = attempt;
    this.submittedAt = submittedAt;
    this.decidedAt = decidedAt;
    this.decidedBy = decidedBy;
    this.rejectReason = rejectReason;
    this.reviewerNote = reviewerNote;
    this.validUntil = validUntil;
    this.createdAt = createdAt;
  }

  static CompanyCase start(UUID ownerId, CompanyRules.Details details, Instant now) {
    return new CompanyCase(UUID.randomUUID(), ownerId, Status.DRAFT, details, null, null, 1, null, null, null, null,
        null, null, now);
  }

  void requireDraft() {
    if (status != Status.DRAFT) {
      throw new VerificationException(VerificationError.WRONG_STATE, "This case is already " + status);
    }
  }

  void changeDetails(CompanyRules.Details newDetails) {
    requireDraft();
    this.details = newDetails;
  }

  void accept(String version, Instant now) {
    requireDraft();
    this.consentVersion = version;
    this.consentAt = now;
  }

  void submit(Instant now) {
    requireDraft();
    this.status = Status.PENDING;
    this.submittedAt = now;
  }

  void approve(UUID reviewer, Instant now) {
    requirePending();
    this.status = Status.APPROVED;
    this.decidedAt = now;
    this.decidedBy = reviewer;
    this.validUntil = now.plus(VALIDITY);
    this.rejectReason = null;
    this.reviewerNote = null;
  }

  void reject(UUID reviewer, String reason, String note, Instant now) {
    requirePending();
    this.status = Status.REJECTED;
    this.decidedAt = now;
    this.decidedBy = reviewer;
    this.rejectReason = reason;
    this.reviewerNote = note;
    this.validUntil = null;
  }

  /** After a rejection the business fixes what was wrong and sends again: a new attempt, consent asked again. */
  void restart() {
    if (status != Status.REJECTED) {
      throw new VerificationException(VerificationError.WRONG_STATE, "Only a rejected case can be sent again");
    }
    this.status = Status.DRAFT;
    this.attempt++;
    this.consentVersion = null;
    this.consentAt = null;
    this.submittedAt = null;
  }

  private void requirePending() {
    if (status != Status.PENDING) {
      throw new VerificationException(VerificationError.WRONG_STATE, "This case is not waiting for a decision");
    }
  }
}
