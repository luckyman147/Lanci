package tn.lanci.identity.verification.domain.casefile.parts;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** A reviewer holding a case for a short time so two people never decide the same one. */
public record Claim(UUID reviewerId, String reviewerName, Instant until) {

  public static final Duration TIME = Duration.ofMinutes(15);

  public boolean isActive(Instant now) {
    return until.isAfter(now);
  }

  /** A new claim, or the renewal of the caller's own; fails while another reviewer holds the case. */
  public static Claim acquire(Claim active, UUID reviewerId, String reviewerName, Instant now) {
    if (active != null && !active.reviewerId().equals(reviewerId)) {
      throw new VerificationException(VerificationError.CASE_CLAIMED, "Another reviewer is working on this case");
    }
    return new Claim(reviewerId, reviewerName, now.plus(TIME));
  }

  public static void requireHeldBy(Claim active, UUID reviewerId) {
    if (active == null || !active.reviewerId().equals(reviewerId)) {
      throw new VerificationException(VerificationError.CLAIM_REQUIRED, "Claim the case first");
    }
  }
}
