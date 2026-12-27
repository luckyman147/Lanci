package tn.lanci.identity.inbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/**
 * The bell: entries are written when something happens to a person (an event from another service, or a decision
 * of this one) and read, marked read and counted by that person only. A person keeps at most {@value #KEEP} entries
 * for {@value #DAYS} days.
 */
@Service
@Transactional
public class InboxService {

  public static final int KEEP = 100;
  public static final int DAYS = 90;
  public static final int PAGE = 20;
  public static final int MAX_PAGE = 50;

  /** One entry as the web app receives it. */
  public record Item(UUID id, String type, JsonNode params, Instant createdAt, boolean read) {}

  public record InboxView(int unread, List<Item> items) {}

  private final JdbcClient jdbc;
  private final ObjectMapper json;
  private final Clock clock;

  InboxService(JdbcClient jdbc, ObjectMapper json, Clock clock) {
    this.jdbc = jdbc;
    this.json = json;
    this.clock = clock;
  }

  /**
   * Adds an entry for a person. With a collapse key, an unread entry with the same key is updated instead (its count
   * goes up and it moves to the top), so a chat of many messages is one entry. An unknown person is ignored.
   */
  public void add(UUID userId, String category, String type, Map<String, Object> params, String collapseKey) {
    Instant now = clock.instant();
    jdbc.sql("INSERT INTO inbox (id, user_id, category, type, params, collapse_key, created_at)"
            + " SELECT :id, :user, :category, :type, CAST(:params AS jsonb), :key, :now"
            + " WHERE EXISTS (SELECT 1 FROM users WHERE id = :user)"
            + " ON CONFLICT (user_id, collapse_key) WHERE read_at IS NULL AND collapse_key IS NOT NULL DO UPDATE SET"
            + " params = jsonb_set(EXCLUDED.params, '{count}',"
            + "   to_jsonb(COALESCE((inbox.params->>'count')::int, 1) + 1)),"
            + " created_at = EXCLUDED.created_at")
        .param("id", UUID.randomUUID()).param("user", userId).param("category", category)
        .param("type", type).param("params", write(params)).param("key", collapseKey)
        .param("now", java.sql.Timestamp.from(now)).update();
    prune(userId, now);
  }

  @Transactional(readOnly = true)
  public InboxView view(UUID userId, int limit) {
    int size = Math.max(1, Math.min(limit, MAX_PAGE));
    List<Item> items = jdbc.sql("SELECT id, type, params::text AS params, created_at, read_at FROM inbox"
            + " WHERE user_id = :user ORDER BY created_at DESC, id LIMIT :limit")
        .param("user", userId).param("limit", size)
        .query((rs, i) -> new Item(rs.getObject("id", UUID.class), rs.getString("type"), read(rs.getString("params")),
            rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("read_at") != null))
        .list();
    return new InboxView(unread(userId), items);
  }

  @Transactional(readOnly = true)
  public int unread(UUID userId) {
    Integer n = jdbc.sql("SELECT count(*) FROM inbox WHERE user_id = :user AND read_at IS NULL")
        .param("user", userId).query(Integer.class).single();
    return n == null ? 0 : n;
  }

  /** Only an entry of this person: another person's id is "not found". */
  public void markRead(UUID userId, UUID id) {
    int changed = jdbc.sql("UPDATE inbox SET read_at = COALESCE(read_at, :now) WHERE id = :id AND user_id = :user")
        .param("now", java.sql.Timestamp.from(clock.instant())).param("id", id).param("user", userId).update();
    if (changed == 0) {
      throw new AuthException(AuthError.NOT_FOUND, "Notification not found");
    }
  }

  public void markAllRead(UUID userId) {
    jdbc.sql("UPDATE inbox SET read_at = :now WHERE user_id = :user AND read_at IS NULL")
        .param("now", java.sql.Timestamp.from(clock.instant())).param("user", userId).update();
  }

  /** Old entries and entries beyond the newest {@value #KEEP} go. */
  private void prune(UUID userId, Instant now) {
    jdbc.sql("DELETE FROM inbox WHERE user_id = :user AND (created_at < :oldest OR id NOT IN"
            + " (SELECT id FROM inbox WHERE user_id = :user ORDER BY created_at DESC, id LIMIT :keep))")
        .param("user", userId).param("oldest", java.sql.Timestamp.from(now.minus(Duration.ofDays(DAYS))))
        .param("keep", KEEP).update();
  }

  private String write(Map<String, Object> params) {
    try {
      return json.writeValueAsString(params == null ? Map.of() : params);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("Notification values cannot be written", e);
    }
  }

  private JsonNode read(String text) {
    try {
      return json.readTree(text);
    } catch (JsonProcessingException e) {
      return json.createObjectNode();
    }
  }
}
