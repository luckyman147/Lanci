package tn.lanci.marketplace.domain.moderation;

import java.util.List;
import java.util.Set;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** What a report and a staff decision may contain. */
public final class ModerationRules {

  /** Reasons a person can pick; free text goes in the details. */
  public static final Set<String> REASONS = Set.of("SPAM", "MISLEADING", "UNSAFE", "DISCRIMINATION", "OTHER");

  public static final int MAX_DETAILS = 500;

  private ModerationRules() {}

  public static String reason(String raw) {
    String reason = raw == null ? "" : raw.strip().toUpperCase();
    if (!REASONS.contains(reason)) {
      throw invalid("reason", "INVALID_REASON");
    }
    return reason;
  }

  /** "Other" needs a few words; every report is limited to {@value #MAX_DETAILS} characters. */
  public static String details(String reason, String raw) {
    String text = raw == null ? "" : raw.strip();
    if (text.length() > MAX_DETAILS) {
      throw invalid("details", "TOO_LONG");
    }
    if ("OTHER".equals(reason) && text.length() < 5) {
      throw invalid("details", "REQUIRED");
    }
    return text;
  }

  /** The reason a staff member gives for a decision (it is kept in the log and sent to the business). */
  public static String reason(String raw, String field) {
    String text = raw == null ? "" : raw.strip();
    if (text.isEmpty()) {
      throw invalid(field, "EMPTY");
    }
    if (text.length() > MAX_DETAILS) {
      throw invalid(field, "TOO_LONG");
    }
    return text;
  }

  private static MarketException invalid(String field, String code) {
    return new MarketException(MarketError.VALIDATION_FAILED, "Invalid " + field, List.of(new FieldIssue(field, code)));
  }
}
