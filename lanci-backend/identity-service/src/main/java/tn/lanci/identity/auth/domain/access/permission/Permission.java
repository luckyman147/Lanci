package tn.lanci.identity.auth.domain.access.permission;

/**
 * One thing a caller may do, named {@code resource:action} (for example {@code user:suspend}).
 *
 * @param sensitive needs mfa=true and a token issued within 5 minutes
 * @param sealed can come only from a role, never from an override
 * @param ownScope enforced by the owning service against the caller's own id
 */
public record Permission(
    String code, String description, boolean sensitive, boolean sealed, boolean ownScope) {}
