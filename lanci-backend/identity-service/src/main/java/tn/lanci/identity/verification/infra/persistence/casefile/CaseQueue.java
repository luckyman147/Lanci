package tn.lanci.identity.verification.infra.persistence.casefile;

import static tn.lanci.identity.verification.infra.persistence.support.Sql.instant;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueCounts;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueRow;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;

/** The list queries behind the reviewer queue (O03). */
@Component
class CaseQueue {

  private final JdbcClient jdbc;

  CaseQueue(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  List<QueueRow> list(QueueTab tab, String name, String cinHash, Instant dayStart) {
    String where = switch (tab) {
      case PENDING -> "status = 'PENDING' AND NOT escalated";
      case ESCALATED -> "status = 'PENDING' AND escalated";
      case DECIDED_TODAY -> "status IN ('APPROVED', 'REJECTED') AND decided_at >= :dayStart";
    };
    String order = tab == QueueTab.DECIDED_TODAY ? "decided_at DESC" : "submitted_at ASC";
    // a filter that was not asked for is not in the SQL, so the queue index (status, submitted_at) stays usable
    StringBuilder sql = new StringBuilder("SELECT id, full_name, school, submitted_at, escalated, claimed_by_name,"
        + " claimed_until FROM verification_cases WHERE " + where);
    if (name != null && !name.isEmpty()) {
      sql.append(" AND position(lower(:name) in lower(full_name)) > 0");
    }
    if (cinHash != null && !cinHash.isEmpty()) {
      sql.append(" AND cin_hash = :hash");
    }
    var statement = jdbc.sql(sql.append(" ORDER BY ").append(order).append(" LIMIT 200").toString());
    if (name != null && !name.isEmpty()) {
      statement = statement.param("name", name);
    }
    if (cinHash != null && !cinHash.isEmpty()) {
      statement = statement.param("hash", cinHash);
    }
    if (tab == QueueTab.DECIDED_TODAY) {
      statement = statement.param("dayStart", Timestamp.from(dayStart));
    }
    return statement.query((rs, i) -> new QueueRow(rs.getObject("id", UUID.class),
        rs.getString("full_name"), rs.getString("school"), instant(rs, "submitted_at"),
        rs.getBoolean("escalated"), rs.getString("claimed_by_name"), instant(rs, "claimed_until"))).list();
  }

  /** Three small index lookups instead of one pass over every case ever decided (this is asked every 30 seconds). */
  QueueCounts counts(Instant dayStart) {
    return jdbc.sql("SELECT (SELECT count(*) FROM verification_cases WHERE status = 'PENDING' AND NOT escalated) AS pending,"
            + " (SELECT count(*) FROM verification_cases WHERE status = 'PENDING' AND escalated) AS escalated,"
            + " (SELECT count(*) FROM verification_cases WHERE status IN ('APPROVED', 'REJECTED')"
            + " AND decided_at >= :dayStart) AS decided")
        .param("dayStart", Timestamp.from(dayStart))
        .query((rs, i) -> new QueueCounts(rs.getInt("pending"), rs.getInt("escalated"), rs.getInt("decided")))
        .single();
  }
}
