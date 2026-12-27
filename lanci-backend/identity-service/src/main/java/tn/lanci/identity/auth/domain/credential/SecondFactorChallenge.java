package tn.lanci.identity.auth.domain.credential;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.auth.domain.session.ClientApp;

/**
 * An open question of the second step. For LOGIN it is created by a correct password and found by the hash of
 * its token; for the settings (ENABLE_EMAIL, DISABLE) it is found by user and purpose. It holds at most one email
 * code at a time (only the hash), counts wrong answers and sends, and dies after a few wrong answers.
 */
public final class SecondFactorChallenge {

  public enum Purpose { LOGIN, ENABLE_EMAIL, DISABLE }

  public static final Duration LIFETIME = Duration.ofMinutes(10);
  public static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
  public static final Duration RESEND_AFTER = Duration.ofSeconds(30);
  public static final int MAX_SENDS = 5;
  public static final int MAX_ATTEMPTS = 5;

  private final UUID id;
  private final UUID userId;
  private final Purpose purpose;
  private final String tokenHash;
  private final ClientApp app;
  private String codeHash;
  private Instant codeExpiresAt;
  private int attempts;
  private int sendCount;
  private Instant lastSentAt;
  private final Instant expiresAt;
  private Instant consumedAt;
  private final Instant createdAt;

  public SecondFactorChallenge(UUID id, UUID userId, Purpose purpose, String tokenHash, ClientApp app,
      String codeHash, Instant codeExpiresAt, int attempts, int sendCount, Instant lastSentAt,
      Instant expiresAt, Instant consumedAt, Instant createdAt) {
    this.id = id;
    this.userId = userId;
    this.purpose = purpose;
    this.tokenHash = tokenHash;
    this.app = app;
    this.codeHash = codeHash;
    this.codeExpiresAt = codeExpiresAt;
    this.attempts = attempts;
    this.sendCount = sendCount;
    this.lastSentAt = lastSentAt;
    this.expiresAt = expiresAt;
    this.consumedAt = consumedAt;
    this.createdAt = createdAt;
  }

  public static SecondFactorChallenge forLogin(UUID userId, String tokenHash, ClientApp app, Instant now) {
    return new SecondFactorChallenge(UUID.randomUUID(), userId, Purpose.LOGIN, tokenHash, app, null, null, 0, 0,
        null, now.plus(LIFETIME), null, now);
  }

  public static SecondFactorChallenge forSettings(UUID userId, Purpose purpose, ClientApp app, Instant now) {
    return new SecondFactorChallenge(UUID.randomUUID(), userId, purpose, null, app, null, null, 0, 0, null,
        now.plus(LIFETIME), null, now);
  }

  /** Not used up, not timed out and not burnt by wrong answers. */
  public boolean isOpen(Instant now) {
    return consumedAt == null && now.isBefore(expiresAt) && attempts < MAX_ATTEMPTS;
  }

  /** Seconds to wait before another email may be sent; 0 when one may go out now. */
  public long secondsUntilResend(Instant now) {
    if (lastSentAt == null) {
      return 0;
    }
    Instant next = lastSentAt.plus(RESEND_AFTER);
    return now.isBefore(next) ? Duration.between(now, next).toSeconds() + 1 : 0;
  }

  public boolean sendsExhausted() {
    return sendCount >= MAX_SENDS;
  }

  public void recordSend(String newCodeHash, Instant now) {
    this.codeHash = newCodeHash;
    this.codeExpiresAt = now.plus(CODE_LIFETIME);
    this.sendCount++;
    this.lastSentAt = now;
  }

  public boolean matchesEmailCode(String candidateHash, Instant now) {
    return codeHash != null && codeExpiresAt != null && now.isBefore(codeExpiresAt)
        && MessageDigest.isEqual(codeHash.getBytes(StandardCharsets.UTF_8),
            candidateHash.getBytes(StandardCharsets.UTF_8));
  }

  public void registerWrongAnswer() {
    attempts++;
  }

  /** A challenge that was answered right is finished; its code never works again. */
  public void consume(Instant now) {
    this.consumedAt = now;
    this.codeHash = null;
  }

  public UUID id() { return id; }
  public UUID userId() { return userId; }
  public Purpose purpose() { return purpose; }
  public String tokenHash() { return tokenHash; }
  public ClientApp app() { return app; }
  public String codeHash() { return codeHash; }
  public Instant codeExpiresAt() { return codeExpiresAt; }
  public int attempts() { return attempts; }
  public int sendCount() { return sendCount; }
  public Instant lastSentAt() { return lastSentAt; }
  public Instant expiresAt() { return expiresAt; }
  public Instant consumedAt() { return consumedAt; }
  public Instant createdAt() { return createdAt; }
}
