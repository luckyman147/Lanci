package tn.lanci.marketplace.infra.persistence.query;

import static tn.lanci.marketplace.infra.persistence.support.Sql.instant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.MarketModels.Search;

/** The read side: opportunities as people see them, joined with their company. */
@Component
public class OpportunityQueries {

  /** The columns people read. {@code %s} is the applicant count and {@code %s} the student's own application. */
  private static final String SELECT = "SELECT o.*, c.name AS company_name, c.sector AS company_sector,"
      + " EXISTS (SELECT 1 FROM company_standing v WHERE v.owner_id = c.owner_id AND v.verified_until > now()) AS company_verified,"
      + " %s AS applicants, %s AS my_application FROM opportunities o JOIN companies c ON c.id = o.company_id";

  /** Only the business that owns an opportunity sees how many people applied. */
  private static final String APPLICANTS = "(SELECT count(*) FROM applications a WHERE a.opportunity_id = o.id)";

  /**
   * What the public may see. Written so that ix_opportunities_public can serve it (newest first, stopping at the
   * page size); the suspended-company check is a lookup in a tiny index instead of a join of every row.
   */
  private static final String PUBLIC = " WHERE o.status = 'ACTIVE' AND o.moderation = 'VISIBLE' AND o.deadline >= :today"
      + " AND NOT EXISTS (SELECT 1 FROM companies s WHERE s.id = o.company_id AND s.suspended)";

  private final JdbcClient jdbc;

  OpportunityQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** The search conditions that were asked for, and nothing else: a condition left empty is not in the SQL. */
  private record Filter(String sql, Map<String, Object> params, boolean needsCompany) {

    static Filter of(Search s) {
      StringBuilder sql = new StringBuilder(PUBLIC);
      Map<String, Object> params = new HashMap<>();
      params.put("today", s.today());
      boolean text = s.text() != null && !s.text().isEmpty();
      if (text) {
        sql.append(" AND position(lower(:text) IN lower(o.title || ' ' || o.description || ' ' || c.name)) > 0");
        params.put("text", s.text());
      }
      if (s.city() != null && !s.city().isEmpty()) {
        sql.append(" AND lower(o.city) = lower(:city)");
        params.put("city", s.city());
      }
      if (s.type() != null) {
        sql.append(" AND o.type = :type");
        params.put("type", s.type().name());
      }
      if (s.mode() != null) {
        sql.append(" AND o.mode = :mode");
        params.put("mode", s.mode().name());
      }
      return new Filter(sql.toString(), params, text);
    }
  }

  public Page<OpportunityView> search(Search s) {
    Filter f = Filter.of(s);
    // the company is only joined to count when the words searched include its name
    int total = jdbc.sql("SELECT count(*) FROM opportunities o" + (f.needsCompany() ? " JOIN companies c ON c.id = o.company_id" : "")
            + f.sql())
        .params(f.params()).query(Integer.class).single();
    List<OpportunityView> items = jdbc.sql(SELECT.formatted("NULL::bigint", "NULL::text") + f.sql()
            + " ORDER BY o.created_at DESC, o.id LIMIT :size OFFSET :offset")
        .params(f.params()).param("size", s.size()).param("offset", s.page() * s.size())
        .query((rs, i) -> view(rs, false)).list();
    return new Page<>(items, total, s.page(), s.size());
  }

  /** An active opportunity; the status of the student's own application is added when they are one. */
  public Optional<OpportunityView> detail(UUID id, UUID studentId) {
    String mine = studentId == null ? "NULL::text"
        : "(SELECT a.status FROM applications a WHERE a.opportunity_id = o.id AND a.student_id = :student)";
    var statement = jdbc.sql(SELECT.formatted("NULL::bigint", mine)
        + " WHERE o.id = :id AND o.status = 'ACTIVE' AND o.moderation = 'VISIBLE' AND NOT c.suspended").param("id", id);
    if (studentId != null) {
      statement = statement.param("student", studentId);
    }
    return statement.query((rs, i) -> view(rs, false)).optional();
  }

  /** Everything the company has, newest first, except what it deleted; includes applicant counts. */
  public List<OpportunityView> ofCompany(UUID companyId) {
    return jdbc.sql(SELECT.formatted(APPLICANTS, "NULL::text") + " WHERE o.company_id = :c AND o.status <> 'DELETED'"
            + " ORDER BY o.created_at DESC, o.id")
        .param("c", companyId).query((rs, i) -> view(rs, true)).list();
  }

  private static OpportunityView view(ResultSet rs, boolean withApplicants) throws SQLException {
    return new OpportunityView(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("description"),
        rs.getString("type"), rs.getString("mode"), rs.getString("city"), (Integer) rs.getObject("budget_min"),
        (Integer) rs.getObject("budget_max"), rs.getObject("deadline", LocalDate.class), rs.getString("status"),
        rs.getString("moderation"), rs.getObject("company_id", UUID.class), rs.getString("company_name"), rs.getString("company_sector"), rs.getBoolean("company_verified"), withApplicants ? rs.getInt("applicants") : null,
        rs.getString("my_application"), instant(rs, "created_at"));
  }
}
