package tn.lanci.marketplace.domain.application;

import java.util.Set;

/**
 * What the student sees (P-02): sent, seen by the business, then the business's answer. After the acceptance the
 * job goes on: the student delivers, the business confirms (see {@code JobRules}).
 */
public enum ApplicationStatus {
  SENT,
  SEEN,
  SHORTLISTED,
  ACCEPTED,
  DECLINED,
  DELIVERED,
  COMPLETED;

  /** The answers a business may move to from this status (the job steps have their own rules). */
  public Set<ApplicationStatus> next() {
    return switch (this) {
      case SENT, SEEN -> Set.of(SHORTLISTED, DECLINED);
      case SHORTLISTED -> Set.of(ACCEPTED, DECLINED);
      case ACCEPTED, DECLINED, DELIVERED, COMPLETED -> Set.of();
    };
  }

  /** The chat is open from the acceptance on, and stays readable after the job is done. */
  public boolean chatOpen() {
    return this == ACCEPTED || this == DELIVERED || this == COMPLETED;
  }
}
