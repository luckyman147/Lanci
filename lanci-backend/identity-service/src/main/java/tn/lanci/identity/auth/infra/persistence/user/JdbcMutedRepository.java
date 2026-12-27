package tn.lanci.identity.auth.infra.persistence.user;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.PreferencePorts.MutedRepository;
import tn.lanci.identity.auth.domain.preferences.NotificationCategory;

@Repository
public class JdbcMutedRepository implements MutedRepository {

  private final JdbcClient jdbc;

  JdbcMutedRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Set<NotificationCategory> mutedBy(UUID userId) {
    Set<NotificationCategory> muted = EnumSet.noneOf(NotificationCategory.class);
    jdbc.sql("SELECT category FROM muted_notifications WHERE user_id = :user").param("user", userId)
        .query((rs, i) -> rs.getString("category")).list()
        .forEach(c -> muted.add(NotificationCategory.valueOf(c)));
    return muted;
  }

  @Override
  public void setMuted(UUID userId, NotificationCategory category, boolean muted, Instant now) {
    if (muted) {
      jdbc.sql("INSERT INTO muted_notifications (user_id, category, muted_at) VALUES (:user, :category, :now)"
              + " ON CONFLICT (user_id, category) DO NOTHING")
          .param("user", userId).param("category", category.name()).param("now", ts(now)).update();
    } else {
      jdbc.sql("DELETE FROM muted_notifications WHERE user_id = :user AND category = :category")
          .param("user", userId).param("category", category.name()).update();
    }
  }
}
