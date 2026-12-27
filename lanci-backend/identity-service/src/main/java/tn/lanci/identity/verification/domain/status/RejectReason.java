package tn.lanci.identity.verification.domain.status;

/** Why a reviewer refused a case; the student sees the matching message and fixes it. */
public enum RejectReason {
  UNREADABLE,
  EXPIRED_CARD,
  NAME_MISMATCH,
  MISSING_DOCUMENT,
  SUSPECTED_FRAUD,
  OTHER
}
