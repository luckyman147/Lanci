package tn.lanci.identity.auth.infra.persistence.user;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.AvatarPorts.AvatarRepository;
import tn.lanci.identity.auth.app.port.AvatarPorts.StoredAvatar;

@Repository
public class JdbcAvatarRepository implements AvatarRepository {

  private final JdbcClient jdbc;

  JdbcAvatarRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void replace(UUID userId, UUID avatarId, String contentType, byte[] bytes, Instant now) {
    delete(userId);
    jdbc.sql("INSERT INTO user_avatars (avatar_id, user_id, content_type, data, created_at)"
            + " VALUES (:id, :user, :type, :data, :now)")
        .param("id", avatarId).param("user", userId).param("type", contentType).param("data", bytes)
        .param("now", ts(now)).update();
  }

  @Override
  public void delete(UUID userId) {
    jdbc.sql("DELETE FROM user_avatars WHERE user_id = :user").param("user", userId).update();
  }

  @Override
  public Optional<StoredAvatar> find(UUID avatarId) {
    return jdbc.sql("SELECT content_type, data FROM user_avatars WHERE avatar_id = :id").param("id", avatarId)
        .query((rs, i) -> new StoredAvatar(rs.getBytes("data"), rs.getString("content_type"))).optional();
  }
}
