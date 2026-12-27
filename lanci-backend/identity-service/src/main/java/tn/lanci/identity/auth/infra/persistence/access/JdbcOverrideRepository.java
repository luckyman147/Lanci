package tn.lanci.identity.auth.infra.persistence.access;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.AccessPorts.OverrideRepository;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.override.PermissionOverride;

@Repository
public class JdbcOverrideRepository implements OverrideRepository {

  private static final RowMapper<PermissionOverride> MAPPER = (rs, i) -> new PermissionOverride(
      rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
      rs.getString("permission_code"), OverrideEffect.valueOf(rs.getString("effect")),
      rs.getString("reason"), rs.getObject("granted_by", UUID.class), instant(rs, "created_at"),
      instant(rs, "expires_at"), instant(rs, "revoked_at"));

  private final JdbcClient jdbc;

  JdbcOverrideRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<PermissionOverride> findByUser(UUID userId) {
    return jdbc.sql("SELECT * FROM permission_overrides WHERE user_id = :user AND revoked_at IS NULL")
        .param("user", userId).query(MAPPER).list();
  }

  @Override
  public Optional<PermissionOverride> findById(UUID id) {
    return jdbc.sql("SELECT * FROM permission_overrides WHERE id = :id").param("id", id)
        .query(MAPPER).optional();
  }

  @Override
  public void save(PermissionOverride o) {
    jdbc.sql("INSERT INTO permission_overrides (id, user_id, permission_code, effect, reason,"
            + " granted_by, created_at, expires_at, revoked_at) VALUES (:id, :user, :code, :effect,"
            + " :reason, :by, :created, :expires, :revoked)"
            + " ON CONFLICT (id) DO UPDATE SET revoked_at = EXCLUDED.revoked_at")
        .param("id", o.id()).param("user", o.userId()).param("code", o.permissionCode())
        .param("effect", o.effect().name()).param("reason", o.reason()).param("by", o.grantedBy())
        .param("created", ts(o.createdAt())).param("expires", ts(o.expiresAt()))
        .param("revoked", ts(o.revokedAt())).update();
  }
}
