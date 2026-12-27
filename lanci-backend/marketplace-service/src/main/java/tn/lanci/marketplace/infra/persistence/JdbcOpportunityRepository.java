package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.MarketModels.Search;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.domain.opportunity.Opportunity;
import tn.lanci.marketplace.domain.opportunity.Opportunity.Content;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;
import tn.lanci.marketplace.domain.opportunity.status.OpportunityStatus;
import tn.lanci.marketplace.infra.persistence.query.OpportunityQueries;

@Repository
public class JdbcOpportunityRepository implements OpportunityRepository {

  private final JdbcClient jdbc;
  private final OpportunityQueries queries;

  JdbcOpportunityRepository(JdbcClient jdbc, OpportunityQueries queries) {
    this.jdbc = jdbc;
    this.queries = queries;
  }

  @Override
  public Optional<Opportunity> findOwned(UUID id, UUID companyId) {
    return jdbc.sql("SELECT * FROM opportunities WHERE id = :id AND company_id = :c")
        .param("id", id).param("c", companyId).query(JdbcOpportunityRepository::read).optional();
  }

  @Override
  public Optional<Opportunity> find(UUID id) {
    return jdbc.sql("SELECT * FROM opportunities WHERE id = :id").param("id", id)
        .query(JdbcOpportunityRepository::read).optional();
  }

  @Override
  public void save(Opportunity o, Instant now) {
    Content c = o.content();
    jdbc.sql("INSERT INTO opportunities (id, company_id, title, description, type, mode, city, budget_min,"
            + " budget_max, deadline, status, created_at, updated_at) VALUES (:id, :company, :title, :description,"
            + " :type, :mode, :city, :min, :max, :deadline, :status, :now, :now)"
            + " ON CONFLICT (id) DO UPDATE SET title = EXCLUDED.title, description = EXCLUDED.description,"
            + " type = EXCLUDED.type, mode = EXCLUDED.mode, city = EXCLUDED.city, budget_min = EXCLUDED.budget_min,"
            + " budget_max = EXCLUDED.budget_max, deadline = EXCLUDED.deadline, status = EXCLUDED.status,"
            + " updated_at = EXCLUDED.updated_at")
        .param("id", o.id()).param("company", o.companyId()).param("title", c.title())
        .param("description", c.description()).param("type", c.type().name()).param("mode", c.mode().name())
        .param("city", c.city()).param("min", c.budgetMin()).param("max", c.budgetMax())
        .param("deadline", c.deadline()).param("status", o.status().name()).param("now", ts(now)).update();
  }

  @Override
  public Page<OpportunityView> search(Search search) {
    return queries.search(search);
  }

  @Override
  public Optional<OpportunityView> detail(UUID id, UUID studentId) {
    return queries.detail(id, studentId);
  }

  @Override
  public List<OpportunityView> ofCompany(UUID companyId) {
    return queries.ofCompany(companyId);
  }

  private static Opportunity read(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new Opportunity(rs.getObject("id", UUID.class), rs.getObject("company_id", UUID.class),
        new Content(rs.getString("title"), rs.getString("description"), OpportunityType.valueOf(rs.getString("type")),
            WorkMode.valueOf(rs.getString("mode")), rs.getString("city"), (Integer) rs.getObject("budget_min"),
            (Integer) rs.getObject("budget_max"), rs.getObject("deadline", java.time.LocalDate.class)),
        OpportunityStatus.valueOf(rs.getString("status")));
  }
}
