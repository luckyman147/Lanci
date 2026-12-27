package tn.lanci.identity.auth.app.profile;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.UpdateProfileCommand;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.EffectivePermissionResolver;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.profile.Profile;

/** Reading the current user (GET /auth/me) and editing the Profile that belongs to the User aggregate. */
@Service
@Transactional
public class ProfileUseCases {

  private final UserRepository users;
  private final EffectivePermissionResolver resolver;
  private final Clock clock;

  ProfileUseCases(UserRepository users, EffectivePermissionResolver resolver, Clock clock) {
    this.users = users;
    this.resolver = resolver;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public UserView me(UUID userId) {
    User user = load(userId);
    return UserView.of(user, resolver.resolve(user), user.requiresMfa());
  }

  public UserView updateProfile(UUID userId, UpdateProfileCommand cmd) {
    Instant now = clock.instant();
    User user = load(userId);
    Profile profile = user.profile(); // the Profile is reached only through its User
    if (cmd.firstName() != null || cmd.lastName() != null) {
      profile.rename(
          cmd.firstName() == null ? profile.firstName() : cmd.firstName(),
          cmd.lastName() == null ? profile.lastName() : cmd.lastName(),
          now);
    }
    if (cmd.displayName() != null) {
      profile.changeDisplayName(cmd.displayName(), now);
    }
    if (cmd.locale() != null) {
      profile.changeLocale(cmd.locale(), now);
    }
    users.save(user);
    return UserView.of(user, resolver.resolve(user), user.requiresMfa());
  }

  private User load(UUID userId) {
    return users
        .findById(userId)
        .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
  }
}
