package tn.lanci.identity.auth.infra.persistence.user;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

/** Stores the User aggregate (users, user_profiles, user_roles) with plain SQL. */
@Repository
public class JdbcUserRepository implements UserRepository {

  private final JdbcClient jdbc;
  private final Clock clock;

  JdbcUserRepository(JdbcClient jdbc, Clock clock) {
    this.jdbc = jdbc;
    this.clock = clock;
  }

  @Override
  public Optional<User> findById(UUID id) {
    return jdbc.sql(UserRows.SELECT + " WHERE u.id = :id" + UserRows.GROUP_BY)
        .param("id", id).query(UserRows::map).optional();
  }

  @Override
  public Optional<User> findByEmail(EmailAddress email) {
    return jdbc.sql(UserRows.SELECT + " WHERE lower(u.email) = :email" + UserRows.GROUP_BY)
        .param("email", email.value()).query(UserRows::map).optional();
  }

  @Override
  public boolean existsByEmail(EmailAddress email) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE lower(email) = :email)")
        .param("email", email.value()).query(Boolean.class).single();
  }

  @Override
  public void save(User user) {
    Instant now = clock.instant();
    jdbc.sql("INSERT INTO users (id, email, password_hash, status, email_verified_at, failed_attempts,"
            + " locked_until, authz_version, terms_version, terms_accepted_at, created_at, updated_at)"
            + " VALUES (:id, :email, :hash, :status, :verified, :failed, :locked, :authz, :tv, :ta,"
            + " :created, :now) ON CONFLICT (id) DO UPDATE SET password_hash = EXCLUDED.password_hash,"
            + " status = EXCLUDED.status, email_verified_at = EXCLUDED.email_verified_at,"
            + " failed_attempts = EXCLUDED.failed_attempts, locked_until = EXCLUDED.locked_until,"
            + " authz_version = EXCLUDED.authz_version, updated_at = EXCLUDED.updated_at")
        .param("id", user.id()).param("email", user.email().value())
        .param("hash", user.passwordHash()).param("status", user.status().name())
        .param("verified", ts(user.emailVerifiedAt())).param("failed", user.failedAttempts())
        .param("locked", ts(user.lockedUntil())).param("authz", user.authzVersion())
        .param("tv", user.terms() == null ? null : user.terms().version())
        .param("ta", user.terms() == null ? null : ts(user.terms().acceptedAt()))
        .param("created", ts(user.createdAt())).param("now", ts(now)).update();
    saveProfile(user);
    saveRoles(user);
  }

  private void saveProfile(User user) {
    var p = user.profile();
    jdbc.sql("INSERT INTO user_profiles (user_id, first_name, last_name, display_name, locale, avatar_id,"
            + " created_at, updated_at) VALUES (:id, :first, :last, :display, :locale, :avatar, :created, :updated)"
            + " ON CONFLICT (user_id) DO UPDATE SET first_name = EXCLUDED.first_name,"
            + " last_name = EXCLUDED.last_name, display_name = EXCLUDED.display_name,"
            + " locale = EXCLUDED.locale, avatar_id = EXCLUDED.avatar_id, updated_at = EXCLUDED.updated_at")
        .param("id", user.id()).param("first", p.firstName()).param("last", p.lastName())
        .param("display", p.displayName()).param("locale", p.locale()).param("avatar", p.avatarId())
        .param("created", ts(p.createdAt())).param("updated", ts(p.updatedAt())).update();
  }

  /** Writes only what changed: most saves (a sign-in, a failed password) leave the roles as they are. */
  private void saveRoles(User user) {
    var names = user.roles().stream().map(Role::name).toList();
    if (names.isEmpty()) {
      jdbc.sql("DELETE FROM user_roles WHERE user_id = :id").param("id", user.id()).update();
      return;
    }
    jdbc.sql("DELETE FROM user_roles WHERE user_id = :id AND role NOT IN (:roles)")
        .param("id", user.id()).param("roles", names).update();
    for (String role : names) {
      jdbc.sql("INSERT INTO user_roles (user_id, role) VALUES (:id, :role) ON CONFLICT (user_id, role) DO NOTHING")
          .param("id", user.id()).param("role", role).update();
    }
  }

  @Override
  public int registerFailureAtomically(UUID userId, int maxAttempts, Instant lockedUntil) {
    return jdbc.sql("UPDATE users SET failed_attempts = failed_attempts + 1,"
            + " status = CASE WHEN failed_attempts + 1 >= :max AND status <> 'SUSPENDED'"
            + " THEN 'LOCKED' ELSE status END,"
            + " locked_until = CASE WHEN failed_attempts + 1 >= :max AND status <> 'SUSPENDED'"
            + " THEN :until ELSE locked_until END WHERE id = :id RETURNING failed_attempts")
        .param("max", maxAttempts).param("until", ts(lockedUntil)).param("id", userId)
        .query(Integer.class).single();
  }

  @Override
  public long countOtherActiveWithRole(Role role, UUID excludingUserId) {
    return jdbc.sql("SELECT count(*) FROM user_roles r JOIN users u ON u.id = r.user_id"
            + " WHERE r.role = :role AND u.status = 'ACTIVE' AND u.id <> :id")
        .param("role", role.name()).param("id", excludingUserId).query(Long.class).single();
  }

  @Override
  public boolean anyWithRole(Role role) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM user_roles WHERE role = :role)")
        .param("role", role.name()).query(Boolean.class).single();
  }
}
