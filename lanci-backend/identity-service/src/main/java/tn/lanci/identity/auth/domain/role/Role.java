package tn.lanci.identity.auth.domain.role;

public enum Role {
  STUDENT,
  BUSINESS,
  REVIEWER,
  SUPPORT,
  ADMIN,
  SUPER_ADMIN;

  /** Staff roles belong to the back office and always need the second step (TOTP). */
  public boolean isStaff() {
    return this != STUDENT && this != BUSINESS;
  }

  /** Only these can be chosen at sign-up. */
  public boolean isSelfService() {
    return !isStaff();
  }
}
