package tn.lanci.identity.auth.domain.access.audit;

public enum AuthzAction {
  STAFF_CREATED,
  ROLE_ASSIGNED,
  ROLE_REMOVED,
  OVERRIDE_GRANTED,
  OVERRIDE_DENIED,
  OVERRIDE_REVOKED,
  USER_SUSPENDED,
  USER_REACTIVATED
}
