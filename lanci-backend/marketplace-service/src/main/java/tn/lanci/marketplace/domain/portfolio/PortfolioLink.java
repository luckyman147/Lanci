package tn.lanci.marketplace.domain.portfolio;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** A link on a student's profile: portfolio site, video, project or anything else. Only http(s) addresses. */
public record PortfolioLink(UUID id, UUID studentId, Kind kind, String label, String url) {

  public enum Kind { PORTFOLIO, VIDEO, PROJECT, OTHER }

  public static final int MAX_PER_STUDENT = 10;
  public static final int MAX_URL = 200;
  public static final int MAX_LABEL = 60;

  public static PortfolioLink create(UUID studentId, Kind kind, String label, String url) {
    List<FieldIssue> issues = new ArrayList<>();
    String address = url == null ? "" : url.trim();
    if (address.isEmpty() || address.length() > MAX_URL || !address.matches("https?://[^\\s<>\"']+")) {
      issues.add(new FieldIssue("url", "LINK_FORMAT"));
    }
    String name = label == null || label.isBlank() ? null : label.trim();
    if (name != null && name.length() > MAX_LABEL) {
      issues.add(new FieldIssue("label", "TOO_LONG"));
    }
    if (kind == null) {
      issues.add(new FieldIssue("kind", "REQUIRED"));
    }
    if (!issues.isEmpty()) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new PortfolioLink(UUID.randomUUID(), studentId, kind, name, address);
  }
}
