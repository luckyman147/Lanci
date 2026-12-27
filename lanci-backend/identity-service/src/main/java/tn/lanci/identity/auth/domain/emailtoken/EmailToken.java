package tn.lanci.identity.auth.domain.emailtoken;

import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/** Single-use token sent by email. Only its SHA-256 hash is stored. */
public final class EmailToken {

  private final UUID id;
  private final UUID userId;
  private final EmailTokenType type;
  private final String tokenHash;
  private final Instant expiresAt;
  private Instant usedAt;
  private final Instant createdAt;

  public EmailToken(
      UUID id,
      UUID userId,
      EmailTokenType type,
      String tokenHash,
      Instant expiresAt,
      Instant usedAt,
      Instant createdAt) {
    this.id = id;
    this.userId = userId;
    this.type = type;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
    this.usedAt = usedAt;
    this.createdAt = createdAt;
  }

  public static EmailToken issue(UUID userId, EmailTokenType type, String tokenHash, Instant now) {
    return new EmailToken(UUID.randomUUID(), userId, type, tokenHash, now.plus(type.ttl()), null, now);
  }

  public boolean isExpired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  public boolean isUsed() {
    return usedAt != null;
  }

  /** @throws AuthException TOKEN_INVALID when already used, TOKEN_EXPIRED when too old */
  public void use(Instant now) {
    if (isUsed()) {
      throw new AuthException(AuthError.TOKEN_INVALID, "Link already used");
    }
    if (isExpired(now)) {
      throw new AuthException(AuthError.TOKEN_EXPIRED, "Link expired");
    }
    this.usedAt = now;
  }

  public UUID id() {
    return id;
  }

  public UUID userId() {
    return userId;
  }

  public EmailTokenType type() {
    return type;
  }

  public String tokenHash() {
    return tokenHash;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public Instant usedAt() {
    return usedAt;
  }

  public Instant createdAt() {
    return createdAt;
  }
}
