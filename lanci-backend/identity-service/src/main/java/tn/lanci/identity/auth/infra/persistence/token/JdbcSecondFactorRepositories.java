package tn.lanci.identity.auth.infra.persistence.token;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.ChallengeRepository;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.Setting;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.SettingRepository;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge.Purpose;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;
import tn.lanci.identity.auth.domain.session.ClientApp;

/** Tables second_factor_settings and second_factor_challenges. */
public final class JdbcSecondFactorRepositories {

  private JdbcSecondFactorRepositories() {}

  @Repository
  static class Settings implements SettingRepository {

    private final JdbcClient jdbc;

    Settings(JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public Optional<Setting> find(UUID userId) {
      return jdbc.sql("SELECT * FROM second_factor_settings WHERE user_id = :user").param("user", userId)
          .query((rs, i) -> new Setting(rs.getObject("user_id", UUID.class), rs.getBoolean("enabled"),
              SecondFactorMethod.valueOf(rs.getString("preferred_method"))))
          .optional();
    }

    @Override
    public void save(Setting s, Instant now) {
      jdbc.sql("INSERT INTO second_factor_settings (user_id, enabled, preferred_method, updated_at)"
              + " VALUES (:user, :enabled, :method, :now) ON CONFLICT (user_id) DO UPDATE SET"
              + " enabled = EXCLUDED.enabled, preferred_method = EXCLUDED.preferred_method,"
              + " updated_at = EXCLUDED.updated_at")
          .param("user", s.userId()).param("enabled", s.enabled()).param("method", s.preferred().name())
          .param("now", ts(now)).update();
    }

    @Override
    public void delete(UUID userId) {
      jdbc.sql("DELETE FROM second_factor_settings WHERE user_id = :user").param("user", userId).update();
    }
  }

  @Repository
  static class Challenges implements ChallengeRepository {

    private final JdbcClient jdbc;

    Challenges(JdbcClient jdbc) {
      this.jdbc = jdbc;
    }

    @Override
    public void save(SecondFactorChallenge c) {
      jdbc.sql("INSERT INTO second_factor_challenges (id, user_id, purpose, token_hash, client_app, code_hash,"
              + " code_expires_at, attempts, send_count, last_sent_at, expires_at, consumed_at, created_at)"
              + " VALUES (:id, :user, :purpose, :token, :app, :code, :codeExpires, :attempts, :sends, :lastSent,"
              + " :expires, :consumed, :created) ON CONFLICT (id) DO UPDATE SET code_hash = EXCLUDED.code_hash,"
              + " code_expires_at = EXCLUDED.code_expires_at, attempts = EXCLUDED.attempts,"
              + " send_count = EXCLUDED.send_count, last_sent_at = EXCLUDED.last_sent_at,"
              + " consumed_at = EXCLUDED.consumed_at")
          .param("id", c.id()).param("user", c.userId()).param("purpose", c.purpose().name())
          .param("token", c.tokenHash()).param("app", c.app().name()).param("code", c.codeHash())
          .param("codeExpires", ts(c.codeExpiresAt())).param("attempts", c.attempts())
          .param("sends", c.sendCount()).param("lastSent", ts(c.lastSentAt()))
          .param("expires", ts(c.expiresAt())).param("consumed", ts(c.consumedAt()))
          .param("created", ts(c.createdAt())).update();
    }

    @Override
    public Optional<SecondFactorChallenge> findByTokenHash(String tokenHash) {
      return jdbc.sql("SELECT * FROM second_factor_challenges WHERE token_hash = :hash").param("hash", tokenHash)
          .query((rs, i) -> map(rs)).optional();
    }

    @Override
    public Optional<SecondFactorChallenge> findLatest(UUID userId, Purpose purpose) {
      return jdbc.sql("SELECT * FROM second_factor_challenges WHERE user_id = :user AND purpose = :purpose"
              + " ORDER BY created_at DESC LIMIT 1")
          .param("user", userId).param("purpose", purpose.name()).query((rs, i) -> map(rs)).optional();
    }

    @Override
    public int sendsSince(UUID userId, Instant since) {
      Integer total = jdbc.sql("SELECT COALESCE(SUM(send_count), 0) FROM second_factor_challenges"
              + " WHERE user_id = :user AND last_sent_at >= :since")
          .param("user", userId).param("since", ts(since)).query(Integer.class).single();
      return total == null ? 0 : total;
    }

    private static SecondFactorChallenge map(java.sql.ResultSet rs) throws java.sql.SQLException {
      return new SecondFactorChallenge(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
          Purpose.valueOf(rs.getString("purpose")), rs.getString("token_hash"),
          ClientApp.valueOf(rs.getString("client_app")), rs.getString("code_hash"),
          instant(rs, "code_expires_at"), rs.getInt("attempts"), rs.getInt("send_count"),
          instant(rs, "last_sent_at"), instant(rs, "expires_at"), instant(rs, "consumed_at"),
          instant(rs, "created_at"));
    }
  }
}
