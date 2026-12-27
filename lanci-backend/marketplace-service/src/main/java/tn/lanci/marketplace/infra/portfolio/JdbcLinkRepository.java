package tn.lanci.marketplace.infra.portfolio;

import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.PortfolioPorts.LinkRepository;
import tn.lanci.marketplace.domain.portfolio.PortfolioLink;

@Repository
public class JdbcLinkRepository implements LinkRepository {

  private final JdbcClient jdbc;

  JdbcLinkRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<PortfolioLink> ofStudent(UUID studentId) {
    return jdbc.sql("SELECT id, student_id, kind, label, url FROM portfolio_links WHERE student_id = :student"
            + " ORDER BY created_at, id")
        .param("student", studentId)
        .query((rs, i) -> new PortfolioLink(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
            PortfolioLink.Kind.valueOf(rs.getString("kind")), rs.getString("label"), rs.getString("url")))
        .list();
  }

  @Override
  public boolean add(PortfolioLink l, Instant now) {
    return jdbc.sql("INSERT INTO portfolio_links (id, student_id, kind, label, url, created_at)"
            + " VALUES (:id, :student, :kind, :label, :url, :now) ON CONFLICT (student_id, url) DO NOTHING")
        .param("id", l.id()).param("student", l.studentId()).param("kind", l.kind().name())
        .param("label", l.label()).param("url", l.url()).param("now", ts(now)).update() == 1;
  }

  @Override
  public boolean remove(UUID studentId, UUID id) {
    return jdbc.sql("DELETE FROM portfolio_links WHERE id = :id AND student_id = :student")
        .param("id", id).param("student", studentId).update() == 1;
  }

  @Override
  public int countOf(UUID studentId) {
    Integer n = jdbc.sql("SELECT count(*) FROM portfolio_links WHERE student_id = :student")
        .param("student", studentId).query(Integer.class).single();
    return n == null ? 0 : n;
  }
}
