package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.domain.company.Company;

@Repository
public class JdbcCompanyRepository implements CompanyRepository {

  private final JdbcClient jdbc;

  JdbcCompanyRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Company> findByOwner(UUID ownerId) {
    return jdbc.sql("SELECT * FROM companies WHERE owner_id = :o").param("o", ownerId)
        .query((rs, i) -> new Company(rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class),
            rs.getString("name"), rs.getString("sector"), rs.getString("city"), rs.getString("description"),
            rs.getString("website")))
        .optional();
  }

  @Override
  public Optional<UUID> ownerOf(UUID companyId) {
    return jdbc.sql("SELECT owner_id FROM companies WHERE id = :id").param("id", companyId)
        .query((rs, i) -> rs.getObject("owner_id", UUID.class)).optional();
  }

  @Override
  public Optional<Instant> createdAt(UUID ownerId) {
    return jdbc.sql("SELECT created_at FROM companies WHERE owner_id = :o").param("o", ownerId)
        .query((rs, i) -> rs.getTimestamp("created_at").toInstant()).optional();
  }

  @Override
  public void save(Company c, Instant now) {
    jdbc.sql("INSERT INTO companies (id, owner_id, name, sector, city, description, website, created_at, updated_at)"
            + " VALUES (:id, :owner, :name, :sector, :city, :description, :website, :now, :now)"
            + " ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, sector = EXCLUDED.sector, city = EXCLUDED.city,"
            + " description = EXCLUDED.description, website = EXCLUDED.website, updated_at = EXCLUDED.updated_at")
        .param("id", c.id()).param("owner", c.ownerId()).param("name", c.name()).param("sector", c.sector())
        .param("city", c.city()).param("description", c.description()).param("website", c.website())
        .param("now", ts(now)).update();
  }
}
