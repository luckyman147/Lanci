package tn.lanci.identity.auth.infra.persistence.token;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.TokenPorts.TotpSecretRepository;
import tn.lanci.identity.auth.domain.credential.TotpSecret;

@Repository
public class JdbcTotpSecretRepository implements TotpSecretRepository {

  private final JdbcClient jdbc;

  JdbcTotpSecretRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<TotpSecret> findByUser(UUID userId) {
    return jdbc.sql("SELECT * FROM totp_secrets WHERE user_id = :user").param("user", userId)
        .query((rs, i) -> new TotpSecret(rs.getObject("user_id", UUID.class),
            rs.getString("secret_encrypted"), rs.getString("key_id"), instant(rs, "confirmed_at"),
            rs.getLong("last_used_step")))
        .optional();
  }

  @Override
  public void deleteByUser(UUID userId) {
    jdbc.sql("DELETE FROM totp_secrets WHERE user_id = :user").param("user", userId).update();
  }

  @Override
  public void save(TotpSecret s, Instant now) {
    jdbc.sql("INSERT INTO totp_secrets (user_id, secret_encrypted, key_id, confirmed_at,"
            + " last_used_step, created_at, updated_at) VALUES (:user, :secret, :key, :confirmed,"
            + " :step, :now, :now) ON CONFLICT (user_id) DO UPDATE SET"
            + " secret_encrypted = EXCLUDED.secret_encrypted, key_id = EXCLUDED.key_id,"
            + " confirmed_at = EXCLUDED.confirmed_at, last_used_step = EXCLUDED.last_used_step,"
            + " updated_at = EXCLUDED.updated_at")
        .param("user", s.userId()).param("secret", s.secretEncrypted()).param("key", s.keyId())
        .param("confirmed", ts(s.confirmedAt())).param("step", s.lastUsedStep())
        .param("now", ts(now)).update();
  }
}
