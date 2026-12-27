package tn.lanci.identity.admin;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The read side of the back office: users and the counters of the dashboard. Reads only, no business rules. */
@Component
public class AdminQueries {

  public record UserRow(UUID id, String email, String name, String status, List<String> roles, Instant createdAt) {}

  public record UserPage(List<UserRow> items, long total, int page, int size) {}

  /** Staff see what they need to help or suspend a person: no password data, no identity documents. */
  public record UserDetail(UUID id, String email, String firstName, String lastName, String displayName,
      String locale, String status, List<String> roles, Instant createdAt, Instant emailVerifiedAt,
      Instant lastSignInAt, String verification) {}

  public record DayCount(String day, long count) {}

  public record Stats(long users, Map<String, Long> usersByRole, Map<String, Long> usersByStatus,
      List<DayCount> newUsersPerDay, long pendingVerifications, long escalatedVerifications,
      long decidedToday) {}

  private final JdbcClient jdbc;

  AdminQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * The people matching the filters that were given, newest first. Only the given filters are in the SQL, so each
   * can use its index. A search by words finds its few matches through the trigram indexes first and reads only
   * those people (a nested loop, on purpose: the planner cannot know how rare the words are); the profile and the
   * roles are read for the page rows only.
   */
  public UserPage users(String q, String role, String status, int page, int size) {
    StringBuilder filters = new StringBuilder();
    Map<String, Object> params = new HashMap<>();
    if (role != null && !role.isBlank()) {
      filters.append(" AND EXISTS (SELECT 1 FROM user_roles r WHERE r.user_id = u.id AND r.role = :role)");
      params.put("role", role);
    }
    if (status != null && !status.isBlank()) {
      filters.append(" AND u.status = :status");
      params.put("status", status);
    }
    String with = "";
    String source;
    if (q != null && !q.isBlank()) {
      String text = q.trim().toLowerCase();
      params.put("like", "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
      with = "WITH hits AS MATERIALIZED (SELECT e.id FROM users e WHERE lower(e.email) LIKE :like"
          + " UNION SELECT n.user_id FROM user_profiles n WHERE lower(n.first_name || ' ' || n.last_name) LIKE :like) ";
      source = " FROM hits h CROSS JOIN LATERAL (SELECT u.id, u.email, u.status, u.created_at FROM users u"
          + " WHERE u.id = h.id" + filters + " OFFSET 0) u";
    } else {
      source = " FROM (SELECT u.id, u.email, u.status, u.created_at FROM users u WHERE true" + filters + ") u";
    }
    long total = jdbc.sql(with + "SELECT count(*)" + source).params(params).query(Long.class).single();
    List<UserRow> items = jdbc.sql(with + "SELECT u.id, u.email::text AS email, u.status, u.created_at,"
            + " trim(p.first_name || ' ' || p.last_name) AS name,"
            + " (SELECT string_agg(r.role, ',' ORDER BY r.role) FROM user_roles r WHERE r.user_id = u.id) AS roles"
            + " FROM (SELECT u.id, u.email, u.status, u.created_at" + source
            + " ORDER BY u.created_at DESC, u.id LIMIT :size OFFSET :offset) u"
            + " JOIN user_profiles p ON p.user_id = u.id ORDER BY u.created_at DESC, u.id")
        .params(params).param("size", size).param("offset", page * size)
        .query((rs, i) -> new UserRow(rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("name"),
            rs.getString("status"), split(rs.getString("roles")), rs.getTimestamp("created_at").toInstant()))
        .list();
    return new UserPage(items, total, page, size);
  }

  public Optional<UserDetail> user(UUID id) {
    return jdbc.sql("SELECT u.id, u.email::text AS email, u.status, u.created_at, u.email_verified_at,"
            + " p.first_name, p.last_name, p.display_name, p.locale,"
            + " (SELECT string_agg(r.role, ',' ORDER BY r.role) FROM user_roles r WHERE r.user_id = u.id) AS roles,"
            + " (SELECT max(t.issued_at) FROM refresh_tokens t WHERE t.user_id = u.id) AS last_sign_in,"
            + " (SELECT v.status FROM verification_cases v WHERE v.student_id = u.id) AS verification"
            + " FROM users u JOIN user_profiles p ON p.user_id = u.id WHERE u.id = :id")
        .param("id", id)
        .query((rs, i) -> new UserDetail(rs.getObject("id", UUID.class), rs.getString("email"),
            rs.getString("first_name"), rs.getString("last_name"), rs.getString("display_name"),
            rs.getString("locale"), rs.getString("status"), split(rs.getString("roles")),
            rs.getTimestamp("created_at").toInstant(), instant(rs.getTimestamp("email_verified_at")),
            instant(rs.getTimestamp("last_sign_in")), rs.getString("verification")))
        .optional();
  }

  public Stats stats() {
    Map<String, Long> byRole = new LinkedHashMap<>();
    jdbc.sql("SELECT role, count(*) AS n FROM user_roles GROUP BY role ORDER BY role")
        .query((rs, i) -> byRole.put(rs.getString("role"), rs.getLong("n"))).list();
    Map<String, Long> byStatus = new LinkedHashMap<>();
    jdbc.sql("SELECT status, count(*) AS n FROM users GROUP BY status ORDER BY status")
        .query((rs, i) -> byStatus.put(rs.getString("status"), rs.getLong("n"))).list();
    long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
    // one pass over the last 14 days (users_created_idx), not one scan per day
    List<DayCount> perDay = jdbc.sql("SELECT to_char(d::date, 'YYYY-MM-DD') AS day, coalesce(c.n, 0) AS n"
            + " FROM generate_series(date_trunc('day', now()) - interval '13 days', date_trunc('day', now()),"
            + " interval '1 day') AS d LEFT JOIN (SELECT date_trunc('day', created_at) AS dd, count(*) AS n FROM users"
            + " WHERE created_at >= date_trunc('day', now()) - interval '13 days' GROUP BY 1) c ON c.dd = d ORDER BY d")
        .query((rs, i) -> new DayCount(rs.getString("day"), rs.getLong("n"))).list();
    long pending = count("SELECT count(*) FROM verification_cases WHERE status = 'PENDING'");
    long escalated = count("SELECT count(*) FROM verification_cases WHERE status = 'PENDING' AND escalated");
    long decided = count("SELECT count(*) FROM verification_cases WHERE status IN ('APPROVED', 'REJECTED')"
        + " AND decided_at >= date_trunc('day', now())");
    return new Stats(total, byRole, byStatus, perDay, pending, escalated, decided);
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  private static List<String> split(String roles) {
    return roles == null || roles.isBlank() ? new ArrayList<>() : List.of(roles.split(","));
  }

  private static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }
}
