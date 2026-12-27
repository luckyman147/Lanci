package tn.lanci.marketplace.domain.application;

import java.net.URI;
import java.util.List;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** What a delivery and a review may be, and from which status each step is possible. */
public final class JobRules {

  public static final int MAX_NOTE = 1000;
  public static final int MAX_LINK = 2000;
  public static final int MAX_COMMENT = 500;
  /** A review stays private until the other side has written, but no longer than this. */
  public static final int REVIEW_PUBLIC_AFTER_DAYS = 14;

  private JobRules() {}

  /** The student hands the work over; only while the job is going on. */
  public static ApplicationStatus afterDelivery(ApplicationStatus now) {
    require(now == ApplicationStatus.ACCEPTED, now, "deliver");
    return ApplicationStatus.DELIVERED;
  }

  public static ApplicationStatus afterConfirmation(ApplicationStatus now) {
    require(now == ApplicationStatus.DELIVERED, now, "confirm");
    return ApplicationStatus.COMPLETED;
  }

  /** The business sends the work back: the job goes on. */
  public static ApplicationStatus afterChangeRequest(ApplicationStatus now) {
    require(now == ApplicationStatus.DELIVERED, now, "ask changes on");
    return ApplicationStatus.ACCEPTED;
  }

  public static void requireCompleted(ApplicationStatus now) {
    require(now == ApplicationStatus.COMPLETED, now, "review");
  }

  public static String cleanNote(String raw, String field) {
    String text = raw == null ? "" : raw.strip();
    if (text.isEmpty() || text.length() > MAX_NOTE) {
      throw invalid(field, text.isEmpty() ? "EMPTY" : "TOO_LONG");
    }
    return text;
  }

  /** An https address: the only kind we hand to the other side to click. */
  public static String cleanLink(String raw) {
    String text = raw == null ? "" : raw.strip();
    if (text.isEmpty()) {
      throw invalid("link", "EMPTY");
    }
    if (text.length() > MAX_LINK) {
      throw invalid("link", "TOO_LONG");
    }
    try {
      URI uri = URI.create(text);
      if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
        throw invalid("link", "LINK_FORMAT");
      }
    } catch (IllegalArgumentException e) {
      throw invalid("link", "LINK_FORMAT");
    }
    return text;
  }

  public static int cleanStars(Integer stars) {
    if (stars == null || stars < 1 || stars > 5) {
      throw invalid("stars", "OUT_OF_RANGE");
    }
    return stars;
  }

  public static String cleanComment(String raw) {
    String text = raw == null ? "" : raw.strip();
    if (text.length() > MAX_COMMENT) {
      throw invalid("comment", "TOO_LONG");
    }
    return text;
  }

  private static void require(boolean ok, ApplicationStatus now, String what) {
    if (!ok) {
      throw new MarketException(MarketError.WRONG_STATE, "Cannot " + what + " a job that is " + now);
    }
  }

  private static MarketException invalid(String field, String code) {
    return new MarketException(MarketError.VALIDATION_FAILED, "Invalid " + field, List.of(new FieldIssue(field, code)));
  }
}
