package tn.lanci.identity.verification.domain.status;

/**
 * State of a verification case (architecture v1.3, section 5.7). "Not started" is not stored: a
 * student without a case has not started.
 */
public enum CaseStatus {
  DRAFT,
  PENDING,
  APPROVED,
  REJECTED,
  EXPIRED;

  public boolean isDecided() {
    return this == APPROVED || this == REJECTED;
  }
}
