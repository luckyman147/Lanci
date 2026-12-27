package tn.lanci.marketplace.infra.persistence;

import static tn.lanci.marketplace.infra.persistence.support.Sql.instant;
import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyStandingRepository;

@Repository
public class JdbcCompanyStandingRepository implements CompanyStandingRepository {

  private final JdbcClient jdbc;

  JdbcCompanyStandingRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Instant> verifiedUntil(UUID ownerId) {
    return jdbc.sql("SELECT verified_until FROM company_standing WHERE owner_id = :o").param("o", ownerId)
        .query((rs, i) -> instant(rs, "verified_until")).optional();
  }

  @Override
  public void verify(UUID ownerId, Instant until, Instant now) {
    jdbc.sql("INSERT INTO company_standing (owner_id, verified_until, updated_at) VALUES (:o, :until, :now)"
            + " ON CONFLICT (owner_id) DO UPDATE SET verified_until = EXCLUDED.verified_until,"
            + " updated_at = EXCLUDED.updated_at")
        .param("o", ownerId).param("until", ts(until)).param("now", ts(now)).update();
  }

  @Override
  public void clear(UUID ownerId) {
    jdbc.sql("DELETE FROM company_standing WHERE owner_id = :o").param("o", ownerId).update();
  }
}
