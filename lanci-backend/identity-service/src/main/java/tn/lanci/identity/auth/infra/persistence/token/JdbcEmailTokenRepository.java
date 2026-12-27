package tn.lanci.identity.auth.infra.persistence.token;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.TokenPorts.EmailTokenRepository;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;

@Repository
public class JdbcEmailTokenRepository implements EmailTokenRepository {

  private final JdbcClient jdbc;

  JdbcEmailTokenRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<EmailToken> findByHash(String tokenHash) {
    return jdbc.sql("SELECT * FROM email_tokens WHERE token_hash = :hash")
        .param("hash", tokenHash)
        .query((rs, i) -> new EmailToken(rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class), EmailTokenType.valueOf(rs.getString("type")),
            rs.getString("token_hash"), instant(rs, "expires_at"), instant(rs, "used_at"),
            instant(rs, "created_at")))
        .optional();
  }

  @Override
  public void save(EmailToken t) {
    jdbc.sql("INSERT INTO email_tokens (id, user_id, type, token_hash, expires_at, used_at, created_at)"
            + " VALUES (:id, :user, :type, :hash, :expires, :used, :created)"
            + " ON CONFLICT (id) DO UPDATE SET used_at = EXCLUDED.used_at")
        .param("id", t.id()).param("user", t.userId()).param("type", t.type().name())
        .param("hash", t.tokenHash()).param("expires", ts(t.expiresAt()))
        .param("used", ts(t.usedAt())).param("created", ts(t.createdAt())).update();
  }

  @Override
  public void invalidateOpen(UUID userId, EmailTokenType type, Instant now) {
    jdbc.sql("UPDATE email_tokens SET used_at = :now WHERE user_id = :user AND type = :type"
            + " AND used_at IS NULL")
        .param("now", ts(now)).param("user", userId).param("type", type.name()).update();
  }
}
