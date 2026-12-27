package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.job.JobRepository;
import tn.lanci.marketplace.domain.application.ApplicationStatus;

@Repository
public class JdbcJobRepository implements JobRepository {

  private static final String JOB = """
      SELECT a.id, a.student_id, c.owner_id, a.student_name, c.name AS business_name, o.title, a.status,
             d.note, d.link, d.delivered_at, d.changes_note, d.changes_at
        FROM applications a
        JOIN opportunities o ON o.id = a.opportunity_id
        JOIN companies c ON c.id = o.company_id
        LEFT JOIN deliveries d ON d.application_id = a.id
       WHERE a.id = :id""";

  private static final String PUBLIC = """
      SELECT r.stars, r.comment, r.author_role, r.created_at, o.title,
             CASE r.author_role WHEN 'STUDENT' THEN a.student_name ELSE c.name END AS author_name
        FROM reviews r
        JOIN applications a ON a.id = r.application_id
        JOIN opportunities o ON o.id = a.opportunity_id
        JOIN companies c ON c.id = o.company_id
       WHERE r.subject_id = :subject
         AND (r.created_at < :cutoff
              OR EXISTS (SELECT 1 FROM reviews other WHERE other.application_id = r.application_id
                                                        AND other.author_id <> r.author_id))
       ORDER BY r.created_at DESC LIMIT 50""";

  private final JdbcClient jdbc;

  JdbcJobRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Job> find(UUID applicationId) {
    return jdbc.sql(JOB).param("id", applicationId).query((rs, i) -> {
      Delivery delivery = rs.getString("note") == null ? null
          : new Delivery(rs.getString("note"), rs.getString("link"), rs.getTimestamp("delivered_at").toInstant(),
              rs.getString("changes_note"),
              rs.getTimestamp("changes_at") == null ? null : rs.getTimestamp("changes_at").toInstant());
      return new Job(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
          rs.getObject("owner_id", UUID.class), rs.getString("student_name"), rs.getString("business_name"),
          rs.getString("title"), ApplicationStatus.valueOf(rs.getString("status")), delivery);
    }).optional();
  }

  @Override
  public void setStatus(UUID applicationId, ApplicationStatus status, Instant now) {
    jdbc.sql("UPDATE applications SET status = :s, updated_at = :now WHERE id = :id")
        .param("s", status.name()).param("now", ts(now)).param("id", applicationId).update();
  }

  @Override
  public void saveDelivery(UUID applicationId, String note, String link, Instant now) {
    // a new delivery replaces the previous one and clears the request for changes it answered
    jdbc.sql("""
            INSERT INTO deliveries (application_id, note, link, delivered_at) VALUES (:id, :note, :link, :now)
            ON CONFLICT (application_id) DO UPDATE SET note = EXCLUDED.note, link = EXCLUDED.link,
              delivered_at = EXCLUDED.delivered_at""")
        .param("id", applicationId).param("note", note).param("link", link).param("now", ts(now)).update();
  }

  @Override
  public void saveChangeRequest(UUID applicationId, String note, Instant now) {
    jdbc.sql("UPDATE deliveries SET changes_note = :note, changes_at = :now WHERE application_id = :id")
        .param("note", note).param("now", ts(now)).param("id", applicationId).update();
  }

  @Override
  public boolean insertReview(Review r) {
    try {
      jdbc.sql("INSERT INTO reviews (id, application_id, author_id, subject_id, author_role, stars, comment, created_at)"
              + " VALUES (:id, :app, :author, :subject, :role, :stars, :comment, :now)")
          .param("id", r.id()).param("app", r.applicationId()).param("author", r.authorId())
          .param("subject", r.subjectId()).param("role", r.authorRole()).param("stars", r.stars())
          .param("comment", r.comment()).param("now", ts(r.createdAt())).update();
      return true;
    } catch (DuplicateKeyException e) {
      return false;
    }
  }

  @Override
  public List<Review> reviewsOf(UUID applicationId) {
    return jdbc.sql("SELECT * FROM reviews WHERE application_id = :a ORDER BY created_at")
        .param("a", applicationId)
        .query((rs, i) -> new Review(rs.getObject("id", UUID.class), rs.getObject("application_id", UUID.class),
            rs.getObject("author_id", UUID.class), rs.getObject("subject_id", UUID.class),
            rs.getString("author_role"), rs.getInt("stars"), rs.getString("comment"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public List<PublicReview> publicAbout(UUID subjectId, Instant olderThan) {
    return jdbc.sql(PUBLIC).param("subject", subjectId).param("cutoff", ts(olderThan))
        .query((rs, i) -> new PublicReview(rs.getInt("stars"), rs.getString("comment"), rs.getString("author_name"),
            rs.getString("author_role"), rs.getString("title"), rs.getTimestamp("created_at").toInstant()))
        .list();
  }
}
