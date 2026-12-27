package tn.lanci.platform.outbox.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tn.lanci.platform.outbox.Outbox;
import tn.lanci.platform.outbox.OutboxEvent;
import tn.lanci.platform.trace.TraceIdFilter;

/** JDBC outbox store. Table outbox_events is created by each service's own Flyway migration. */
@Repository
public class JdbcOutbox implements Outbox {

  /** Delays after failed attempt 1..4; the 5th failure marks the event FAILED (v1.3 section 3.4). */
  static final List<Duration> BACKOFF =
      List.of(Duration.ofSeconds(2), Duration.ofSeconds(10), Duration.ofMinutes(1), Duration.ofMinutes(10));

  static final int MAX_ATTEMPTS = BACKOFF.size() + 1;

  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final Clock clock;

  public JdbcOutbox(JdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.clock = clock;
  }

  @Override
  public UUID append(String type, Map<String, Object> data, Map<String, Object> secrets) {
    UUID id = UUID.randomUUID();
    Instant now = clock.instant();
    String payload;
    try {
      payload =
          mapper.writeValueAsString(
              Map.of(
                  "data", data == null ? Map.of() : data,
                  "secrets", secrets == null ? Map.of() : secrets));
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("Outbox payload is not serializable", e);
    }
    jdbc.update(
        "INSERT INTO outbox_events(id, type, payload, status, attempts, next_attempt_at, trace_id, created_at)"
            + " VALUES (?, ?, ?::jsonb, 'NEW', 0, ?, ?, ?)",
        id,
        type,
        payload,
        Timestamp.from(now),
        TraceIdFilter.current(),
        Timestamp.from(now));
    return id;
  }

  /** Locks due rows; must run inside a transaction. Several instances never take the same row. */
  List<OutboxEvent> lockDue(Instant now, int limit) {
    return jdbc.query(
        "SELECT id, type, payload::text AS payload, trace_id, attempts, created_at FROM outbox_events"
            + " WHERE status = 'NEW' AND next_attempt_at <= ? ORDER BY created_at LIMIT ?"
            + " FOR UPDATE SKIP LOCKED",
        (rs, i) -> {
          JsonNode payload = parse(rs.getString("payload"));
          return new OutboxEvent(
              rs.getObject("id", UUID.class),
              rs.getString("type"),
              payload.path("data"),
              payload.path("secrets"),
              rs.getTimestamp("created_at").toInstant(),
              rs.getString("trace_id"),
              rs.getInt("attempts"));
        },
        Timestamp.from(now),
        limit);
  }

  /** Marks SENT and removes the secrets from the stored payload in the same statement. */
  void markSent(UUID id, Instant now) {
    jdbc.update(
        "UPDATE outbox_events SET status = 'SENT', sent_at = ?, attempts = attempts + 1,"
            + " last_error = NULL, payload = payload - 'secrets' WHERE id = ?",
        Timestamp.from(now),
        id);
  }

  void markFailedAttempt(OutboxEvent event, Instant now, String error) {
    int attempts = event.attempts() + 1;
    String safeError = error == null ? null : error.substring(0, Math.min(error.length(), 300));
    if (attempts >= MAX_ATTEMPTS) {
      jdbc.update(
          "UPDATE outbox_events SET status = 'FAILED', attempts = ?, last_error = ? WHERE id = ?",
          attempts,
          safeError,
          event.id());
    } else {
      jdbc.update(
          "UPDATE outbox_events SET attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?",
          attempts,
          Timestamp.from(now.plus(BACKOFF.get(attempts - 1))),
          safeError,
          event.id());
    }
  }

  /** FAILED rows older than the cutoff must not keep raw tokens forever. */
  int scrubFailedOlderThan(Instant cutoff) {
    return jdbc.update(
        "UPDATE outbox_events SET payload = payload - 'secrets' WHERE status = 'FAILED' AND created_at < ?",
        Timestamp.from(cutoff));
  }

  public long count(String status) {
    Long n =
        jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE status = ?", Long.class, status);
    return n == null ? 0 : n;
  }

  private JsonNode parse(String json) {
    try {
      return mapper.readTree(json);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Corrupt outbox payload", e);
    }
  }
}
