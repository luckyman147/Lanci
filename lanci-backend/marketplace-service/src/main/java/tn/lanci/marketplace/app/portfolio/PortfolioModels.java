package tn.lanci.marketplace.app.portfolio;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the portfolio screens receive. Image addresses are random, so a hidden project's are never guessable. */
public final class PortfolioModels {

  private PortfolioModels() {}

  public record ImageView(UUID id, String url) {}

  /** An extra link of a project: a web page (LINK) or a video (VIDEO). */
  public record MediaLinkView(UUID id, String kind, String url) {}

  public record ProjectView(UUID id, String title, String description, String link, List<String> tags,
      boolean visible, List<ImageView> images, List<MediaLinkView> links, Instant createdAt) {}

  /** What a student types. */
  public record Command(String title, String description, String link, List<String> tags, Boolean visible) {}

  /** An image ready to be sent to a browser. */
  public record Served(byte[] bytes, String contentType) {}
}
