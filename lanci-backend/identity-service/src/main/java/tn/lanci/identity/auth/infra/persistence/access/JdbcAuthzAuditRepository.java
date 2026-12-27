package tn.lanci.identity.auth.infra.persistence.access;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.AccessPorts.AuthzAuditRepository;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.access.audit.AuthzAuditEvent;

/** Insert-only: the runtime database user has no UPDATE or DELETE on authz_audit. */
@Repository
public class JdbcAuthzAuditRepository implements AuthzAuditRepository {

  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final JdbcClient jdbc;
  private final ObjectMapper mapper;

  JdbcAuthzAuditRepository(JdbcClient jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  @Override
  public void append(AuthzAuditEvent e) {
    jdbc.sql("INSERT INTO authz_audit (id, actor_id, target_user_id, action, detail, at)"
            + " VALUES (:id, :actor, :target, :action, CAST(:detail AS jsonb), :at)")
        .param("id", e.id()).param("actor", e.actorId()).param("target", e.targetUserId())
        .param("action", e.action().name()).param("detail", json(e.detail()))
        .param("at", ts(e.at())).update();
  }

  @Override
  public List<AuthzAuditEvent> findByTarget(UUID targetUserId, Instant since) {
    return jdbc.sql("SELECT id, actor_id, target_user_id, action, detail::text AS detail, at"
            + " FROM authz_audit WHERE target_user_id = :target AND at >= :since ORDER BY at")
        .param("target", targetUserId).param("since", ts(since))
        .query((rs, i) -> new AuthzAuditEvent(rs.getObject("id", UUID.class),
            rs.getObject("actor_id", UUID.class), rs.getObject("target_user_id", UUID.class),
            AuthzAction.valueOf(rs.getString("action")), parse(rs.getString("detail")),
            instant(rs, "at")))
        .list();
  }

  private String json(Map<String, Object> detail) {
    try {
      return mapper.writeValueAsString(detail);
    } catch (JsonProcessingException ex) {
      throw new IllegalArgumentException("Audit detail is not serializable", ex);
    }
  }

  private Map<String, Object> parse(String json) {
    try {
      return mapper.readValue(json, MAP);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Corrupt audit detail", ex);
    }
  }
}
