package tn.lanci.identity.verification.domain.error;

/** Everything that can go wrong in verification; the API layer maps each one to an HTTP status. */
public enum VerificationError {
  VALIDATION_FAILED,
  CONSENT_REQUIRED,
  FILE_REJECTED,
  WRONG_STATE,
  CASE_CLAIMED,
  CLAIM_REQUIRED,
  NOT_FOUND,
  STORAGE_UNAVAILABLE
}
