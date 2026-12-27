package tn.lanci.marketplace.domain.portfolio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** One project in a student's portfolio (PF-01, PF-02). Hidden projects are never shown to anybody else. */
public record Project(UUID id, UUID studentId, String title, String description, String link, List<String> tags,
    boolean visible) {

  public static final int MAX_MEDIA = 5;
  public static final int MAX_TAGS = 5;
  public static final int MAX_TAG_LENGTH = 24;

  /** A checked extra link: kind LINK or VIDEO and an http(s) address. */
  public record MediaDraft(String kind, String url) {}

  public static MediaDraft media(String kind, String url) {
    List<FieldIssue> issues = new ArrayList<>();
    String address = url == null ? "" : url.trim();
    if (address.isEmpty() || address.length() > 200 || !address.matches("https?://[^\\s<>\"']+")) {
      issues.add(new FieldIssue("url", "LINK_FORMAT"));
    }
    if (!"LINK".equals(kind) && !"VIDEO".equals(kind)) {
      issues.add(new FieldIssue("kind", "REQUIRED"));
    }
    if (!issues.isEmpty()) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new MediaDraft(kind, address);
  }

  public static Project create(UUID studentId, String title, String description, String link, List<String> tags,
      boolean visible) {
    return of(UUID.randomUUID(), studentId, title, description, link, tags, visible);
  }

  /** The same project with new content; the id, the owner and the visibility do not change. */
  public Project edit(String newTitle, String newDescription, String newLink, List<String> newTags) {
    return of(id, studentId, newTitle, newDescription, newLink, newTags, visible);
  }

  public Project withVisibility(boolean show) {
    return new Project(id, studentId, title, description, link, tags, show);
  }

  private static Project of(UUID id, UUID student, String title, String description, String link, List<String> tags,
      boolean visible) {
    List<FieldIssue> issues = new ArrayList<>();
    required(issues, "title", title, 120);
    required(issues, "description", description, 2000);
    String url = link == null || link.isBlank() ? null : link.trim();
    if (url != null && (url.length() > 200 || !url.matches("https?://\\S+"))) {
      issues.add(new FieldIssue("link", "LINK_FORMAT"));
    }
    List<String> clean = tags(issues, tags);
    if (!issues.isEmpty()) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new Project(id, student, title.trim(), description.trim(), url, clean, visible);
  }

  /** Trimmed, without duplicates (any case), at most five of at most 24 characters, no commas. */
  private static List<String> tags(List<FieldIssue> issues, List<String> raw) {
    Map<String, String> unique = new LinkedHashMap<>();
    for (String tag : raw == null ? List.<String>of() : raw) {
      String t = tag == null ? "" : tag.trim();
      if (t.isEmpty() || t.length() > MAX_TAG_LENGTH || t.contains(",")) {
        issues.add(new FieldIssue("tags", "TAG_FORMAT"));
        break;
      }
      unique.putIfAbsent(t.toLowerCase(Locale.ROOT), t);
    }
    if (unique.size() > MAX_TAGS) {
      issues.add(new FieldIssue("tags", "TOO_MANY_TAGS"));
    }
    return List.copyOf(unique.values());
  }

  private static void required(List<FieldIssue> issues, String field, String value, int max) {
    if (value == null || value.isBlank()) {
      issues.add(new FieldIssue(field, "REQUIRED"));
    } else if (value.trim().length() > max) {
      issues.add(new FieldIssue(field, "TOO_LONG"));
    }
  }
}
