package tn.lanci.identity.verification.infra.persistence.document;

import static tn.lanci.identity.verification.infra.persistence.support.Sql.ts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.platform.trace.TraceIdFilter;

/** Writes the two insert-only trails. It has no method to read, change or delete a row. */
@Repository
public class JdbcAuditTrail implements AuditTrail {

  /** Decisions of a reviewer also show in the back office activity log; routine steps (claims, uploads) do not. */
  private static final Set<String> DECISIONS = Set.of("APPROVED", "REJECTED", "ESCALATED");

  private final JdbcClient jdbc;
  private final ObjectMapper mapper;
  private final AuditLog activity;

  JdbcAuditTrail(JdbcClient jdbc, ObjectMapper mapper, AuditLog activity) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.activity = activity;
  }

  @Override
  public void record(UUID caseId, UUID actorId, String action, Map<String, Object> detail, Instant at) {
    try {
      jdbc.sql("INSERT INTO review_events (id, case_id, actor_id, action, detail, at)"
              + " VALUES (:id, :c, :a, :action, CAST(:detail AS jsonb), :at)")
          .param("id", UUID.randomUUID()).param("c", caseId).param("a", actorId).param("action", action)
          .param("detail", mapper.writeValueAsString(detail)).param("at", ts(at)).update();
      if (DECISIONS.contains(action)) {
        Object note = detail.getOrDefault("note", detail.get("reason"));
        activity.record(actorId, "VERIFICATION_" + action, "VERIFICATION_CASE", caseId.toString(),
            note == null ? null : note.toString(), detail);
      }
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Audit detail is not serialisable", e);
    }
  }

  @Override
  public void documentOpened(UUID caseId, DocumentKind kind, UUID reviewerId, Instant at) {
    jdbc.sql("INSERT INTO document_access_log (id, case_id, kind, reviewer_id, trace_id, at)"
            + " VALUES (:id, :c, :k, :r, :trace, :at)")
        .param("id", UUID.randomUUID()).param("c", caseId).param("k", kind.name()).param("r", reviewerId)
        .param("trace", TraceIdFilter.current()).param("at", ts(at)).update();
  }
}
