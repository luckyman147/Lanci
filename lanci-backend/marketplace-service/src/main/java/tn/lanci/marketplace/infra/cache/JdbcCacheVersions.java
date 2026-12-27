package tn.lanci.marketplace.infra.cache;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.MarketPorts.CacheVersions;

@Repository
public class JdbcCacheVersions implements CacheVersions {

  private final JdbcClient jdbc;

  JdbcCacheVersions(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public long current(String name) {
    return jdbc.sql("SELECT version FROM cache_versions WHERE name = :n").param("n", name)
        .query(Long.class).optional().orElse(0L);
  }
}
