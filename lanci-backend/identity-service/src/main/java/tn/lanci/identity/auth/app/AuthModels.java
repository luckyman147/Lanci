package tn.lanci.identity.auth.app;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessToken;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.profile.Profile;

/** Commands and views of the auth module's public interfaces. */
public final class AuthModels {

  private AuthModels() {}

  // ---- commands ----
  public record RegisterCommand(
      String firstName,
      String lastName,
      String email,
      String password,
      Role role,
      String locale,
      String termsVersion,
      boolean termsAccepted) {}

  public record LoginCommand(String email, String password, String otp, ClientApp app) {}

  public record UpdateProfileCommand(
      String firstName, String lastName, String displayName, String locale) {}

  public record CreateStaffCommand(
      String email, String firstName, String lastName, String locale, Set<Role> roles) {}

  public record OverrideCommand(
      String permission, OverrideEffect effect, String reason, Instant expiresAt) {}

  // ---- views ----
  public record ProfileView(
      String firstName, String lastName, String displayName, String locale, String avatarUrl) {
    public static ProfileView of(Profile p) {
      String avatar = p.avatarId() == null ? null : "/api/v1/auth/avatars/" + p.avatarId();
      return new ProfileView(p.firstName(), p.lastName(), p.displayName(), p.locale(), avatar);
    }
  }

  public record UserView(
      UUID id,
      String email,
      Set<Role> roles,
      List<String> permissions,
      String status,
      boolean mfa,
      ProfileView profile) {
    public static UserView of(User u, EffectivePermissions perms, boolean mfa) {
      return new UserView(
          u.id(), u.email().value(), u.roles(), perms.sorted(), u.status().name(), mfa, ProfileView.of(u.profile()));
    }
  }

  public record RegisterResult(UUID id, String status) {}

  /** Result of a sign-in or refresh. refreshToken is null when the refresh was a parallel-request grace answer. */
  public record SessionResult(
      AccessToken accessToken, String refreshToken, Duration refreshTtl, UserView user) {}

  public record TotpSetup(String otpauthUri, String secret) {}

  /**
   * The second step of a student or business account. {@code methods} are those the person can pick at sign-in
   * (email is always one of them while the step is on); {@code method} is the one offered first.
   */
  public record SecondFactorView(boolean enabled, String method, boolean totpConfigured, List<String> methods) {}

  public record EmailCodeSent(long resendAfterSeconds, long expiresInSeconds) {}

  public record RolesView(List<String> roles, java.util.Map<String, List<String>> permissionsByRole) {}

  public record PermissionInfo(
      String code, String description, boolean sensitive, boolean sealed, boolean ownScope) {}
}
