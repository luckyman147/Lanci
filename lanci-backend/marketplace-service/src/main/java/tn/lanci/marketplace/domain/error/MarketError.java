package tn.lanci.marketplace.domain.error;

/** Everything that can go wrong in the marketplace; the API maps each one to an HTTP status. */
public enum MarketError {
  VALIDATION_FAILED,
  COMPANY_REQUIRED,
  NOT_FOUND,
  WRONG_STATE,
  STUDENT_NOT_VERIFIED,
  COMPANY_NOT_VERIFIED,
  ALREADY_APPLIED,
  OPPORTUNITY_CLOSED,
  IDENTITY_UNAVAILABLE,
  TOO_MANY_MESSAGES
}
