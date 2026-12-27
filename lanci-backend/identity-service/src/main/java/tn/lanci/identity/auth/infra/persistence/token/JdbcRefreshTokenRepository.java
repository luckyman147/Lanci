package tn.lanci.identity.auth.infra.persistence.token;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.session.RefreshToken;

@Repository
public class JdbcRefreshTokenRepository implements RefreshTokenRepository {

  private final JdbcClient jdbc;

  JdbcRefreshTokenRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<RefreshToken> findByHash(String tokenHash) {
    return jdbc.sql("SELECT * FROM refresh_tokens WHERE token_hash = :hash")
        .param("hash", tokenHash)
        .query((rs, i) -> new RefreshToken(rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class), rs.getObject("family_id", UUID.class),
            rs.getString("token_hash"), ClientApp.valueOf(rs.getString("client_app")),
            instant(rs, "issued_at"), instant(rs, "expires_at"), instant(rs, "family_expires_at"),
            instant(rs, "rotated_at"), instant(rs, "revoked_at")))
        .optional();
  }

  @Override
  public void save(RefreshToken t) {
    jdbc.sql("INSERT INTO refresh_tokens (id, user_id, family_id, token_hash, client_app, issued_at,"
            + " expires_at, family_expires_at, rotated_at, revoked_at) VALUES (:id, :user, :family,"
            + " :hash, :app, :issued, :expires, :cap, :rotated, :revoked)"
            + " ON CONFLICT (id) DO UPDATE SET rotated_at = EXCLUDED.rotated_at,"
            + " revoked_at = EXCLUDED.revoked_at")
        .param("id", t.id()).param("user", t.userId()).param("family", t.familyId())
        .param("hash", t.tokenHash()).param("app", t.clientApp().name())
        .param("issued", ts(t.issuedAt())).param("expires", ts(t.expiresAt()))
        .param("cap", ts(t.familyExpiresAt())).param("rotated", ts(t.rotatedAt()))
        .param("revoked", ts(t.revokedAt())).update();
  }

  @Override
  public void revokeFamily(UUID familyId, Instant now) {
    jdbc.sql("UPDATE refresh_tokens SET revoked_at = :now WHERE family_id = :family"
            + " AND revoked_at IS NULL")
        .param("now", ts(now)).param("family", familyId).update();
  }

  @Override
  public void revokeAllForUser(UUID userId, Instant now) {
    jdbc.sql("UPDATE refresh_tokens SET revoked_at = :now WHERE user_id = :user"
            + " AND revoked_at IS NULL")
        .param("now", ts(now)).param("user", userId).update();
  }
}
