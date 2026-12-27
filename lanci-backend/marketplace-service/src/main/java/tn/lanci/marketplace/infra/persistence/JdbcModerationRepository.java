package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.moderation.ModerationRepository;

@Repository
public class JdbcModerationRepository implements ModerationRepository {

  private final JdbcClient jdbc;

  JdbcModerationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Target> target(UUID opportunityId) {
    return jdbc.sql("SELECT o.id, o.title, o.company_id, c.owner_id, o.moderation FROM opportunities o"
            + " JOIN companies c ON c.id = o.company_id WHERE o.id = :id")
        .param("id", opportunityId)
        .query((rs, i) -> new Target(rs.getObject("id", UUID.class), rs.getString("title"),
            rs.getObject("company_id", UUID.class), rs.getObject("owner_id", UUID.class), rs.getString("moderation")))
        .optional();
  }

  @Override
  public boolean isPublic(UUID opportunityId) {
    return jdbc.sql("SELECT count(*) FROM opportunities o JOIN companies c ON c.id = o.company_id"
            + " WHERE o.id = :id AND o.moderation = 'VISIBLE' AND NOT c.suspended")
        .param("id", opportunityId).query(Long.class).single() > 0;
  }

  @Override
  public boolean insertReport(UUID id, UUID opportunityId, UUID reporterId, String reason, String details,
      Instant at) {
    try {
      jdbc.sql("INSERT INTO opportunity_reports (id, opportunity_id, reporter_id, reason, details, created_at)"
              + " VALUES (:id, :o, :r, :reason, :details, :at)")
          .param("id", id).param("o", opportunityId).param("r", reporterId).param("reason", reason)
          .param("details", details).param("at", ts(at)).update();
      return true;
    } catch (DuplicateKeyException e) {
      return false;
    }
  }

  @Override
  public QueuePage queue(boolean openOnly, int page, int size) {
    // only the opportunities that still have an open report are read (ix_reports_open); their other reports are counted too
    String scope = openOnly
        ? " WHERE r.opportunity_id IN (SELECT x.opportunity_id FROM opportunity_reports x WHERE x.status = 'OPEN')" : "";
    String from = " FROM opportunity_reports r JOIN opportunities o ON o.id = r.opportunity_id"
        + " JOIN companies c ON c.id = o.company_id" + scope + " GROUP BY o.id, c.name";
    int total = jdbc.sql("SELECT count(*) FROM (SELECT o.id" + from + ") t").query(Integer.class).single();
    List<QueueRow> rows = jdbc.sql("SELECT o.id, o.title, c.name AS company, o.moderation,"
            + " count(*) FILTER (WHERE r.status = 'OPEN') AS open_n, count(*) AS total_n,"
            + " max(r.created_at) AS last_at, string_agg(DISTINCT r.reason, ',' ORDER BY r.reason) AS reasons"
            + from + " ORDER BY open_n DESC, last_at DESC LIMIT :size OFFSET :offset")
        .param("size", size).param("offset", page * size)
        .query((rs, i) -> new QueueRow(rs.getObject("id", UUID.class), rs.getString("title"),
            rs.getString("company"), rs.getString("moderation"), rs.getInt("open_n"), rs.getInt("total_n"),
            rs.getTimestamp("last_at").toInstant(), List.of(rs.getString("reasons").split(","))))
        .list();
    return new QueuePage(rows, total, page, size);
  }

  @Override
  public Optional<Detail> detail(UUID opportunityId) {
    List<ReportRow> reports = jdbc.sql("SELECT reason, details, status, created_at FROM opportunity_reports"
            + " WHERE opportunity_id = :id ORDER BY created_at DESC")
        .param("id", opportunityId)
        .query((rs, i) -> new ReportRow(rs.getString("reason"), rs.getString("details"), rs.getString("status"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
    return jdbc.sql("SELECT o.id, o.title, o.description, o.type, o.mode, o.city, o.budget_min, o.budget_max,"
            + " o.status, o.moderation, o.moderation_reason, c.name AS company, c.sector"
            + " FROM opportunities o JOIN companies c ON c.id = o.company_id WHERE o.id = :id")
        .param("id", opportunityId)
        .query((rs, i) -> new Detail(rs.getObject("id", UUID.class), rs.getString("title"),
            rs.getString("description"), rs.getString("type"), rs.getString("mode"), rs.getString("city"),
            (Integer) rs.getObject("budget_min"), (Integer) rs.getObject("budget_max"), rs.getString("status"),
            rs.getString("moderation"), rs.getString("moderation_reason"), rs.getString("company"),
            rs.getString("sector"), reports))
        .optional();
  }

  @Override
  public int openReports(UUID opportunityId) {
    return jdbc.sql("SELECT count(*) FROM opportunity_reports WHERE opportunity_id = :id AND status = 'OPEN'")
        .param("id", opportunityId).query(Integer.class).single();
  }

  @Override
  public void setModeration(UUID opportunityId, String moderation, String reason) {
    jdbc.sql("UPDATE opportunities SET moderation = :m, moderation_reason = :r WHERE id = :id")
        .param("m", moderation).param("r", reason).param("id", opportunityId).update();
  }

  @Override
  public void closeReports(UUID opportunityId, String status, UUID decidedBy, Instant at) {
    jdbc.sql("UPDATE opportunity_reports SET status = :s, decided_by = :by, decided_at = :at"
            + " WHERE opportunity_id = :id AND status = 'OPEN'")
        .param("s", status).param("by", decidedBy).param("at", ts(at)).param("id", opportunityId).update();
  }

  @Override
  public void setCompanySuspended(UUID ownerId, boolean suspended) {
    jdbc.sql("UPDATE companies SET suspended = :s WHERE owner_id = :o AND suspended <> :s")
        .param("s", suspended).param("o", ownerId).update();
  }

  @Override
  public Stats stats() {
    Map<String, Long> opportunities =
        counts("SELECT status AS k, count(*) AS n FROM opportunities GROUP BY status ORDER BY status");
    Map<String, Long> moderation =
        counts("SELECT moderation AS k, count(*) AS n FROM opportunities GROUP BY moderation ORDER BY moderation");
    Map<String, Long> applications =
        counts("SELECT status AS k, count(*) AS n FROM applications GROUP BY status ORDER BY status");
    long companies = one("SELECT count(*) FROM companies");
    long suspended = one("SELECT count(*) FROM companies WHERE suspended");
    long completed = one("SELECT count(*) FROM applications WHERE status = 'COMPLETED'");
    long reviews = one("SELECT count(*) FROM reviews");
    Double avg = jdbc.sql("SELECT avg(stars)::float8 FROM reviews").query(Double.class).optional().orElse(null);
    long open = one("SELECT count(DISTINCT opportunity_id) FROM opportunity_reports WHERE status = 'OPEN'");
    // one pass over the last 14 days (ix_applications_created), not one scan per day
    List<DayCount> perDay = jdbc.sql("SELECT to_char(d::date, 'YYYY-MM-DD') AS day, coalesce(c.n, 0) AS n"
            + " FROM generate_series(date_trunc('day', now()) - interval '13 days', date_trunc('day', now()),"
            + " interval '1 day') AS d LEFT JOIN (SELECT date_trunc('day', created_at) AS dd, count(*) AS n"
            + " FROM applications WHERE created_at >= date_trunc('day', now()) - interval '13 days' GROUP BY 1) c"
            + " ON c.dd = d ORDER BY d")
        .query((rs, i) -> new DayCount(rs.getString("day"), rs.getLong("n"))).list();
    return new Stats(opportunities, moderation, applications, companies, suspended, completed,
        avg == null ? 0 : Math.round(avg * 10) / 10.0, reviews, open, perDay);
  }

  private Map<String, Long> counts(String sql) {
    Map<String, Long> map = new LinkedHashMap<>();
    jdbc.sql(sql).query((rs, i) -> map.put(rs.getString("k"), rs.getLong("n"))).list();
    return map;
  }

  private long one(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }
}
