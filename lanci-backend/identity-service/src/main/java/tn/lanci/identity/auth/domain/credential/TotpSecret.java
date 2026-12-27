package tn.lanci.identity.auth.domain.credential;

import java.time.Instant;
import java.util.UUID;

/** TOTP secret of a staff user. The secret itself is stored encrypted (AES-256-GCM). */
public final class TotpSecret {

  private final UUID userId;
  private String secretEncrypted;
  private final String keyId;
  private Instant confirmedAt;
  private long lastUsedStep;

  public TotpSecret(
      UUID userId, String secretEncrypted, String keyId, Instant confirmedAt, long lastUsedStep) {
    this.userId = userId;
    this.secretEncrypted = secretEncrypted;
    this.keyId = keyId;
    this.confirmedAt = confirmedAt;
    this.lastUsedStep = lastUsedStep;
  }

  public boolean isConfirmed() {
    return confirmedAt != null;
  }

  public void confirm(long step, Instant now) {
    this.confirmedAt = now;
    this.lastUsedStep = step;
  }

  /** A code can be used once: its time step must be newer than the last accepted one. */
  public boolean acceptStep(long step) {
    if (step <= lastUsedStep) {
      return false;
    }
    this.lastUsedStep = step;
    return true;
  }

  public void replaceSecret(String newSecretEncrypted) {
    this.secretEncrypted = newSecretEncrypted;
    this.confirmedAt = null;
    this.lastUsedStep = 0;
  }

  public UUID userId() {
    return userId;
  }

  public String secretEncrypted() {
    return secretEncrypted;
  }

  public String keyId() {
    return keyId;
  }

  public Instant confirmedAt() {
    return confirmedAt;
  }

  public long lastUsedStep() {
    return lastUsedStep;
  }
}
