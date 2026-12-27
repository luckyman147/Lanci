package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Where the pictures of people rest. */
public final class AvatarPorts {

  private AvatarPorts() {}

  public record StoredAvatar(byte[] bytes, String contentType) {}

  public interface AvatarRepository {
    /** Keeps one picture per person: the new one replaces the old. */
    void replace(UUID userId, UUID avatarId, String contentType, byte[] bytes, Instant now);

    void delete(UUID userId);

    Optional<StoredAvatar> find(UUID avatarId);
  }
}
