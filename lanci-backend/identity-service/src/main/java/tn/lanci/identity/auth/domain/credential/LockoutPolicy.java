package tn.lanci.identity.auth.domain.credential;

import java.time.Duration;

/** 5 wrong passwords lock the account for 15 minutes (story A-03). */
public record LockoutPolicy(int maxAttempts, Duration lockDuration) {

  public static final LockoutPolicy DEFAULT = new LockoutPolicy(5, Duration.ofMinutes(15));

  public int attemptsLeft(int failedAttempts) {
    return Math.max(0, maxAttempts - failedAttempts);
  }
}
