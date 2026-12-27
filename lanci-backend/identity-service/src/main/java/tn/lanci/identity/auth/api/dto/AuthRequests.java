package tn.lanci.identity.auth.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;
import tn.lanci.identity.auth.domain.role.Role;

/** JSON bodies accepted by the API. Sizes are capped here so oversized input never reaches the domain. */
public final class AuthRequests {

  private AuthRequests() {}

  public record RegisterRequest(
      @NotBlank @Size(max = 80) String firstName,
      @NotBlank @Size(max = 80) String lastName,
      @NotBlank @Size(max = 254) String email,
      @NotBlank @Size(max = 128) String password,
      @NotNull Role role,
      @NotBlank @Size(max = 5) String locale,
      @Size(max = 32) String termsVersion,
      boolean termsAccepted) {}

  public record EmailRequest(@NotBlank @Size(max = 254) String email) {}

  public record TokenRequest(@NotBlank @Size(max = 200) String token) {}

  public record ResetRequest(
      @NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 128) String newPassword) {}

  public record LoginRequest(
      @NotBlank @Size(max = 254) String email,
      @NotBlank @Size(max = 128) String password,
      @Size(max = 10) String otp) {}

  /** Mobile clients send the refresh token in the body; the web uses the cookie. */
  public record RefreshRequest(@Size(max = 200) String refreshToken) {}

  public record CodeRequest(@NotBlank @Size(max = 10) String code) {}

  public record ChallengeRequest(@NotBlank @Size(max = 200) String challengeToken) {}

  public record SecondFactorVerifyRequest(
      @NotBlank @Size(max = 200) String challengeToken,
      @NotNull SecondFactorMethod method,
      @NotBlank @Size(max = 10) String code) {}

  /** purpose: ENABLE (turn the email method on) or DISABLE (turn the step off). */
  public record EmailCodeRequest(@NotBlank @Size(max = 10) String purpose) {}

  public record MethodRequest(@NotNull SecondFactorMethod method) {}

  public record DisableSecondFactorRequest(
      @NotBlank @Size(max = 128) String password,
      @NotNull SecondFactorMethod method,
      @NotBlank @Size(max = 10) String code) {}

  public record UpdateProfileRequest(
      @Size(max = 80) String firstName,
      @Size(max = 80) String lastName,
      @Size(max = 80) String displayName,
      @Size(max = 5) String locale) {}

  public record CreateStaffRequest(
      @NotBlank @Size(max = 254) String email,
      @NotBlank @Size(max = 80) String firstName,
      @NotBlank @Size(max = 80) String lastName,
      @Size(max = 5) String locale,
      @NotEmpty Set<Role> roles) {}

  public record AssignRolesRequest(@NotEmpty Set<Role> roles) {}

  public record OverrideRequest(
      @NotBlank @Size(max = 64) String permission,
      @NotNull OverrideEffect effect,
      @NotBlank @Size(max = 300) String reason,
      Instant expiresAt) {}
}
