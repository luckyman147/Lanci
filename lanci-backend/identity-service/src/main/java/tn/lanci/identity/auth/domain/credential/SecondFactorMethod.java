package tn.lanci.identity.auth.domain.credential;

/** How a person proves the second step after the password. */
public enum SecondFactorMethod {
  /** A code from an authenticator app. */
  TOTP,
  /** A one-time code sent to the account email. */
  EMAIL
}
