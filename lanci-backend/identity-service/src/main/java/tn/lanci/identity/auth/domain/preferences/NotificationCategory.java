package tn.lanci.identity.auth.domain.preferences;

/**
 * Kinds of email a person may turn off. Security and account emails (confirmation, password reset, verification
 * codes, suspension) are not here: they are always sent.
 */
public enum NotificationCategory {
  /** The result of the student verification. */
  VERIFICATION,
  /** A new applicant (business) and an accepted application (student). */
  APPLICATIONS,
  /** A new chat message. */
  MESSAGES,
  /** Work delivered, changes asked, job completed. */
  JOBS,
  /** An opportunity hidden, removed or restored by the team. */
  MODERATION
}
