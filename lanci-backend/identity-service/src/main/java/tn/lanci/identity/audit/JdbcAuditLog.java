package tn.lanci.identity.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Writes with the caller's transaction; reads join the profile to show who the actor is. */
@Repository
public class JdbcAuditLog implements AuditLog {

  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final JdbcClient jdbc;
  private final ObjectMapper mapper;
  private final Clock clock;

  JdbcAuditLog(JdbcClient jdbc, ObjectMapper mapper, Clock clock) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.clock = clock;
  }

  @Override
  public void record(UUID actorId, String action, String targetType, String targetId, String reason,
      Map<String, Object> detail) {
    jdbc.sql("INSERT INTO audit_log (id, actor_id, action, target_type, target_id, reason, detail, at)"
            + " VALUES (:id, :actor, :action, :type, :target, :reason, CAST(:detail AS jsonb), :at)")
        .param("id", UUID.randomUUID()).param("actor", actorId).param("action", action)
        .param("type", targetType).param("target", targetId).param("reason", reason)
        .param("detail", json(detail == null ? Map.of() : detail))
        .param("at", Timestamp.from(clock.instant())).update();
  }

  /**
   * Only the filters that were given are in the SQL, so each can use its index (newest first, by action, by
   * person or opportunity, by day). The actor's name is joined for the page rows only.
   */
  @Override
  public Page search(Query q) {
    StringBuilder where = new StringBuilder(" WHERE true");
    Map<String, Object> params = new HashMap<>();
    String action = blank(q.action());
    String target = blank(q.targetId());
    if (action != null) {
      where.append(" AND a.action = :action");
      params.put("action", action);
    }
    if (q.actorId() != null) {
      where.append(" AND a.actor_id = :actor");
      params.put("actor", q.actorId());
    }
    if (target != null) {
      where.append(" AND a.target_id = :target");
      params.put("target", target);
    }
    if (q.from() != null) {
      where.append(" AND a.at >= :from");
      params.put("from", Timestamp.from(q.from()));
    }
    if (q.to() != null) {
      where.append(" AND a.at < :to");
      params.put("to", Timestamp.from(q.to()));
    }
    long total = jdbc.sql("SELECT count(*) FROM audit_log a" + where).params(params).query(Long.class).single();
    var items = jdbc.sql("SELECT a.id, a.actor_id, a.action, a.target_type, a.target_id, a.reason, a.at, a.detail::text AS detail,"
            + " trim(coalesce(p.first_name, '') || ' ' || coalesce(p.last_name, '')) AS actor_name"
            + " FROM (SELECT a.* FROM audit_log a" + where + " ORDER BY a.at DESC, a.id LIMIT :size OFFSET :offset) a"
            + " LEFT JOIN user_profiles p ON p.user_id = a.actor_id ORDER BY a.at DESC, a.id")
        .params(params).param("size", q.size()).param("offset", q.page() * q.size())
        .query((rs, i) -> new Entry(rs.getObject("id", UUID.class), rs.getObject("actor_id", UUID.class),
            blankToNull(rs.getString("actor_name")), rs.getString("action"), rs.getString("target_type"),
            rs.getString("target_id"), rs.getString("reason"), parse(rs.getString("detail")),
            rs.getTimestamp("at").toInstant()))
        .list();
    return new Page(items, total, q.page(), q.size());
  }

  private static String blank(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private String json(Map<String, Object> detail) {
    try {
      return mapper.writeValueAsString(detail);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("Audit detail is not serializable", e);
    }
  }

  private Map<String, Object> parse(String json) {
    try {
      return mapper.readValue(json, MAP);
    } catch (JsonProcessingException e) {
      return Map.of();
    }
  }
}
