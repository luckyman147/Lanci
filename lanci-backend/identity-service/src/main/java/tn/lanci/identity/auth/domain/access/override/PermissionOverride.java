package tn.lanci.identity.auth.domain.access.override;

import java.time.Instant;
import java.util.UUID;

/** A time-boxed GRANT or a DENY for one user and one permission. DENY always wins. */
public final class PermissionOverride {

  private final UUID id;
  private final UUID userId;
  private final String permissionCode;
  private final OverrideEffect effect;
  private final String reason;
  private final UUID grantedBy;
  private final Instant createdAt;
  private final Instant expiresAt;
  private Instant revokedAt;

  public PermissionOverride(
      UUID id,
      UUID userId,
      String permissionCode,
      OverrideEffect effect,
      String reason,
      UUID grantedBy,
      Instant createdAt,
      Instant expiresAt,
      Instant revokedAt) {
    this.id = id;
    this.userId = userId;
    this.permissionCode = permissionCode;
    this.effect = effect;
    this.reason = reason;
    this.grantedBy = grantedBy;
    this.createdAt = createdAt;
    this.expiresAt = expiresAt;
    this.revokedAt = revokedAt;
  }

  public boolean isActive(Instant now) {
    return revokedAt == null && (expiresAt == null || now.isBefore(expiresAt));
  }

  public void revoke(Instant now) {
    if (revokedAt == null) {
      revokedAt = now;
    }
  }

  public UUID id() {
    return id;
  }

  public UUID userId() {
    return userId;
  }

  public String permissionCode() {
    return permissionCode;
  }

  public OverrideEffect effect() {
    return effect;
  }

  public String reason() {
    return reason;
  }

  public UUID grantedBy() {
    return grantedBy;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public Instant revokedAt() {
    return revokedAt;
  }
}
