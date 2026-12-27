package tn.lanci.marketplace.domain.chat;

import java.util.List;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** What a chat message may be: some text, not blank, not longer than {@link #MAX_BODY}. */
public final class ChatRules {

  public static final int MAX_BODY = 2000;
  public static final int MAX_PER_MINUTE = 30;

  private ChatRules() {}

  /** The text to store: trimmed, or a validation error. */
  public static String clean(String raw) {
    String text = raw == null ? "" : raw.strip();
    if (text.isEmpty() || text.length() > MAX_BODY) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "The message has the wrong length",
          List.of(new FieldIssue("body", text.isEmpty() ? "EMPTY" : "TOO_LONG")));
    }
    return text;
  }
}
