package tn.lanci.platform.security.permission;

import java.util.Set;

/**
 * Permission codes shared by every service (architecture plan, section 7.2). Which role holds which
 * permission is data owned by identity-service; the codes and their sensitivity are shared here so
 * every service can enforce them the same way.
 */
public final class Permissions {

  private Permissions() {}

  // Everyone signed in
  public static final String PROFILE_OWN_READ = "profile:own:read";
  public static final String PROFILE_OWN_UPDATE = "profile:own:update";
  public static final String OPPORTUNITY_BROWSE = "opportunity:browse";

  // Student
  public static final String VERIFICATION_OWN_SUBMIT = "verification:own:submit";
  public static final String APPLICATION_OWN_CREATE = "application:own:create";
  public static final String APPLICATION_OWN_READ = "application:own:read";
  public static final String PORTFOLIO_OWN_MANAGE = "portfolio:own:manage";
  public static final String AI_CHAT_USE = "ai:chat:use";

  // Business
  public static final String BUSINESS_OWN_MANAGE = "business:own:manage";
  public static final String OPPORTUNITY_OWN_MANAGE = "opportunity:own:manage";
  public static final String APPLICATION_RECEIVED_READ = "application:received:read";
  public static final String APPLICATION_RECEIVED_DECIDE = "application:received:decide";
  public static final String AI_BRIEF_USE = "ai:brief:use";

  // Student and business: talk after an application is accepted
  public static final String CHAT_OWN_USE = "chat:own:use";

  // The job after the acceptance
  public static final String JOB_OWN_DELIVER = "job:own:deliver";
  public static final String JOB_RECEIVED_DECIDE = "job:received:decide";
  public static final String REVIEW_OWN_WRITE = "review:own:write";
  public static final String REPORT_OWN_CREATE = "report:own:create";

  // Staff
  public static final String IDENTITY_DOCUMENT_OPEN = "identity:document:open";
  public static final String VERIFICATION_DECIDE = "verification:decide";
  public static final String VERIFICATION_CASE_READ = "verification:case:read";
  public static final String USER_READ = "user:read";
  public static final String USER_SUSPEND = "user:suspend";
  public static final String OPPORTUNITY_MODERATE = "opportunity:moderate";
  public static final String CATALOG_MANAGE = "catalog:manage";
  public static final String TEAM_MANAGE = "team:manage";
  public static final String AUDIT_READ = "audit:read";
  public static final String ACCESS_OVERRIDE = "access:override";

  /** Needs mfa=true and a token issued within the last 5 minutes. */
  public static final Set<String> SENSITIVE =
      Set.of(
          IDENTITY_DOCUMENT_OPEN,
          VERIFICATION_DECIDE,
          USER_SUSPEND,
          OPPORTUNITY_MODERATE,
          TEAM_MANAGE,
          ACCESS_OVERRIDE);

  /** Can only come from a role, never from an override. */
  public static final Set<String> SEALED = Set.of(IDENTITY_DOCUMENT_OPEN);
}
