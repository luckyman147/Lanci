package tn.lanci.identity.auth.app.profile;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.AvatarPorts.AvatarRepository;
import tn.lanci.identity.auth.app.port.AvatarPorts.StoredAvatar;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.platform.image.SafeImage;

/**
 * The picture of a person. Only a real JPEG or PNG of at most 512 KB is accepted (the first bytes are checked, not the claimed
 * type); it is then rewritten from its pixels, which drops metadata and anything hidden in the file. A new picture gets a new random address.
 */
@Service
@Transactional
public class AvatarUseCases {

  public static final int MAX_BYTES = 512 * 1024;

  private final UserRepository users;
  private final AvatarRepository avatars;
  private final Clock clock;

  AvatarUseCases(UserRepository users, AvatarRepository avatars, Clock clock) {
    this.users = users;
    this.avatars = avatars;
    this.clock = clock;
  }

  public void set(UUID userId, byte[] bytes) {
    SafeImage.Result image = optimise(bytes);
    Instant now = clock.instant();
    User user = load(userId);
    UUID avatarId = UUID.randomUUID();
    avatars.replace(userId, avatarId, image.contentType(), image.bytes(), now);
    user.profile().changeAvatar(avatarId, now);
    users.save(user);
  }

  public void remove(UUID userId) {
    User user = load(userId);
    avatars.delete(userId);
    user.profile().changeAvatar(null, clock.instant());
    users.save(user);
  }

  @Transactional(readOnly = true)
  public Optional<StoredAvatar> serve(UUID avatarId) {
    return avatars.find(avatarId);
  }

  /** Checked for hidden code, scaled to at most 512 px and written again, so only the pixels are kept. */
  private static SafeImage.Result optimise(byte[] bytes) {
    try {
      return SafeImage.process(bytes, MAX_BYTES, 512, 16_000_000L, 0.85f);
    } catch (SafeImage.Refused e) {
      throw refused(e.code());
    }
  }

  private static AuthException refused(String code) {
    return new AuthException(AuthError.VALIDATION_FAILED, "The picture is not accepted", Map.of(),
        List.of(new AuthException.FieldIssue("file", code)));
  }

  private User load(UUID userId) {
    return users.findById(userId).orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
  }
}
