package tn.lanci.identity.admin.settings;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.platform.error.ApiProblemException;

/**
 * The few values an admin may tune while the platform runs. Each key has a default and a range kept in code, so a
 * wrong click can never set a nonsense value; other services read them from the internal endpoint and cache them.
 */
@Service
@Transactional
public class PlatformSettings {

  /** One tunable value: whole number between {@code min} and {@code max}. */
  public enum Key {
    AI_DAILY_LIMIT("ai.dailyLimit", 30, 1, 500, "AI assistant messages per student per day"),
    REVIEWS_PUBLIC_AFTER_DAYS("reviews.publicAfterDays", 14, 1, 60,
        "Days after which a review is public even if the other side did not write one"),
    CHAT_MAX_PER_MINUTE("chat.maxPerMinute", 30, 1, 120, "Chat messages one person can send per minute");

    private final String code;
    private final int fallback;
    private final int min;
    private final int max;
    private final String description;

    Key(String code, int fallback, int min, int max, String description) {
      this.code = code;
      this.fallback = fallback;
      this.min = min;
      this.max = max;
      this.description = description;
    }

    public String code() { return code; }

    static Key of(String code) {
      for (Key k : values()) {
        if (k.code.equals(code)) {
          return k;
        }
      }
      throw new ApiProblemException(404, "NOT_FOUND", "Unknown setting", null);
    }
  }

  public record Setting(String key, int value, int defaultValue, int min, int max, String description,
      Instant updatedAt, String updatedBy) {}

  private final JdbcClient jdbc;
  private final AuditLog audit;
  private final Clock clock;

  PlatformSettings(JdbcClient jdbc, AuditLog audit, Clock clock) {
    this.jdbc = jdbc;
    this.audit = audit;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<Setting> all() {
    Map<String, Object[]> stored = new LinkedHashMap<>();
    jdbc.sql("SELECT s.key, s.value, s.updated_at, trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')) AS who"
            + " FROM platform_settings s LEFT JOIN user_profiles p ON p.user_id = s.updated_by")
        .query((rs, i) -> stored.put(rs.getString("key"),
            new Object[] {rs.getString("value"), rs.getTimestamp("updated_at"), rs.getString("who")}))
        .list();
    List<Setting> out = new ArrayList<>();
    for (Key k : Key.values()) {
      Object[] row = stored.get(k.code);
      int value = row == null ? k.fallback : parse(k, (String) row[0]);
      Instant at = row == null ? null : ((Timestamp) row[1]).toInstant();
      String who = row == null || ((String) row[2]).isBlank() ? null : (String) row[2];
      out.add(new Setting(k.code, value, k.fallback, k.min, k.max, k.description, at, who));
    }
    return out;
  }

  /** What other services read: key to value, defaults filled in. */
  @Transactional(readOnly = true)
  public Map<String, Integer> values() {
    Map<String, Integer> map = new LinkedHashMap<>();
    all().forEach(s -> map.put(s.key(), s.value()));
    return map;
  }

  public Setting set(UUID actorId, String code, int value) {
    Key key = Key.of(code);
    if (value < key.min || value > key.max) {
      throw new ApiProblemException(HttpStatus.UNPROCESSABLE_ENTITY.value(), "OUT_OF_RANGE",
          "The value must be between " + key.min + " and " + key.max, null);
    }
    int before = all().stream().filter(s -> s.key().equals(code)).findFirst().orElseThrow().value();
    jdbc.sql("INSERT INTO platform_settings (key, value, updated_by, updated_at) VALUES (:k, :v, :by, :at)"
            + " ON CONFLICT (key) DO UPDATE SET value = EXCLUDED.value, updated_by = EXCLUDED.updated_by,"
            + " updated_at = EXCLUDED.updated_at")
        .param("k", code).param("v", Integer.toString(value)).param("by", actorId)
        .param("at", Timestamp.from(clock.instant())).update();
    audit.record(actorId, "SETTING_CHANGED", "SETTING", code, null, Map.of("from", before, "to", value));
    return all().stream().filter(s -> s.key().equals(code)).findFirst().orElseThrow();
  }

  private static int parse(Key key, String raw) {
    try {
      int v = Integer.parseInt(raw);
      return v < key.min || v > key.max ? key.fallback : v;
    } catch (NumberFormatException e) {
      return key.fallback;
    }
  }
}
