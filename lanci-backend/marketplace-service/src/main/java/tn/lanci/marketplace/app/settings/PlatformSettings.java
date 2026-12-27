package tn.lanci.marketplace.app.settings;

/** The values staff may tune in the back office that this service uses. Always answers: defaults when unknown. */
public interface PlatformSettings {

  int DEFAULT_CHAT_MAX_PER_MINUTE = 30;
  int DEFAULT_REVIEWS_PUBLIC_AFTER_DAYS = 14;

  /** Chat messages one person may send per minute. */
  int chatMaxPerMinute();

  /** Days after which a review is public even if the other side did not write one. */
  int reviewsPublicAfterDays();
}
