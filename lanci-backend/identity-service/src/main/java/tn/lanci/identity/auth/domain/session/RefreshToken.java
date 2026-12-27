package tn.lanci.identity.auth.domain.session;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Opaque refresh token, rotated on every use. Only its SHA-256 hash is stored. */
public final class RefreshToken {

  private final UUID id;
  private final UUID userId;
  private final UUID familyId;
  private final String tokenHash;
  private final ClientApp clientApp;
  private final Instant issuedAt;
  private final Instant expiresAt;
  private final Instant familyExpiresAt;
  private Instant rotatedAt;
  private Instant revokedAt;

  public RefreshToken(
      UUID id,
      UUID userId,
      UUID familyId,
      String tokenHash,
      ClientApp clientApp,
      Instant issuedAt,
      Instant expiresAt,
      Instant familyExpiresAt,
      Instant rotatedAt,
      Instant revokedAt) {
    this.id = id;
    this.userId = userId;
    this.familyId = familyId;
    this.tokenHash = tokenHash;
    this.clientApp = clientApp;
    this.issuedAt = issuedAt;
    this.expiresAt = expiresAt;
    this.familyExpiresAt = familyExpiresAt;
    this.rotatedAt = rotatedAt;
    this.revokedAt = revokedAt;
  }

  /** First token of a new family (a sign-in). */
  public static RefreshToken startFamily(
      UUID userId, ClientApp app, String tokenHash, Instant now) {
    return startFamily(userId, app, tokenHash, now, app.isBackOffice());
  }

  /** {@code team}: a staff member, whose session keeps the back office limits on any front end. */
  public static RefreshToken startFamily(
      UUID userId, ClientApp app, String tokenHash, Instant now, boolean team) {
    Instant familyCap = SessionPolicy.familyCap(app, team).map(now::plus).orElse(null);
    return next(UUID.randomUUID(), userId, app, tokenHash, now, familyCap, team);
  }

  /** Successor created at rotation; keeps the family and its hard cap. */
  public RefreshToken successor(String newHash, Instant now) {
    return successor(newHash, now, clientApp.isBackOffice());
  }

  public RefreshToken successor(String newHash, Instant now, boolean team) {
    return next(familyId, userId, clientApp, newHash, now, familyExpiresAt, team);
  }

  private static RefreshToken next(
      UUID familyId, UUID userId, ClientApp app, String hash, Instant now, Instant familyCap, boolean team) {
    Instant expires = now.plus(SessionPolicy.refreshTtl(app, team));
    if (familyCap != null && expires.isAfter(familyCap)) {
      expires = familyCap;
    }
    return new RefreshToken(
        UUID.randomUUID(), userId, familyId, hash, app, now, expires, familyCap, null, null);
  }

  public boolean isActive(Instant now) {
    return revokedAt == null && rotatedAt == null && now.isBefore(expiresAt);
  }

  public boolean isRotated() {
    return rotatedAt != null;
  }

  public boolean isRevoked() {
    return revokedAt != null;
  }

  /** Rotated a moment ago: a parallel refresh from another tab, not a replay. */
  public boolean isWithinGrace(Instant now, Duration grace) {
    return revokedAt == null && rotatedAt != null && now.isBefore(rotatedAt.plus(grace));
  }

  public boolean isExpired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  public void markRotated(Instant now) {
    this.rotatedAt = now;
  }

  public void revoke(Instant now) {
    if (revokedAt == null) {
      this.revokedAt = now;
    }
  }

  public UUID id() {
    return id;
  }

  public UUID userId() {
    return userId;
  }

  public UUID familyId() {
    return familyId;
  }

  public String tokenHash() {
    return tokenHash;
  }

  public ClientApp clientApp() {
    return clientApp;
  }

  public Instant issuedAt() {
    return issuedAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public Instant familyExpiresAt() {
    return familyExpiresAt;
  }

  public Instant rotatedAt() {
    return rotatedAt;
  }

  public Instant revokedAt() {
    return revokedAt;
  }
}
