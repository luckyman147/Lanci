package tn.lanci.identity.auth.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.UserView;

/** JSON bodies returned by the API (the other responses reuse the views of the app layer). */
public final class AuthResponses {

  private AuthResponses() {}

  /**
   * @param refreshToken present only for mobile clients; the web gets it as an HTTP-only cookie
   * @param user null for a refresh answered inside the grace window
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SessionResponse(
      String accessToken, String tokenType, long expiresIn, UserView user, String refreshToken) {

    public static SessionResponse of(SessionResult result, Instant now, boolean includeRefresh) {
      long seconds = Math.max(0, Duration.between(now, result.accessToken().expiresAt()).toSeconds());
      return new SessionResponse(result.accessToken().value(), "Bearer", seconds, result.user(),
          includeRefresh ? result.refreshToken() : null);
    }
  }

  public record OverrideCreated(UUID id) {}
}
