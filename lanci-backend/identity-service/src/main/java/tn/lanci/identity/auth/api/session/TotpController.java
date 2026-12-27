package tn.lanci.identity.auth.api.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.CodeRequest;
import tn.lanci.identity.auth.api.dto.AuthResponses.SessionResponse;
import tn.lanci.identity.auth.api.support.ClientAppResolver;
import tn.lanci.identity.auth.api.support.RefreshCookieWriter;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.domain.session.ClientApp;

/**
 * BO-01: a team member's first sign-in. Called with the short enrolment token returned by login;
 * no back-office screen exists yet, so these are used through the OpenAPI page and tests.
 */
@RestController
@RequestMapping("/api/v1/auth/totp")
public class TotpController {

  private static final String STAFF = "hasAnyRole('REVIEWER','SUPPORT','ADMIN','SUPER_ADMIN')";

  private final AuthFacade auth;
  private final ClientAppResolver apps;
  private final RefreshCookieWriter cookies;
  private final Clock clock;

  TotpController(AuthFacade auth, ClientAppResolver apps, RefreshCookieWriter cookies, Clock clock) {
    this.auth = auth;
    this.apps = apps;
    this.cookies = cookies;
    this.clock = clock;
  }

  @PostMapping("/setup")
  @PreAuthorize(STAFF)
  public TotpSetup setup(@AuthenticationPrincipal Jwt jwt) {
    return auth.startTotpEnrolment(UUID.fromString(jwt.getSubject()));
  }

  @PostMapping("/activate")
  @PreAuthorize(STAFF)
  public SessionResponse activate(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request,
      HttpServletResponse response, @Valid @RequestBody CodeRequest body) {
    ClientApp app = apps.resolve(request);
    SessionResult result = auth.activateTotp(UUID.fromString(jwt.getSubject()), body.code(), app);
    cookies.write(response, result.refreshToken(), result.refreshTtl());
    return SessionResponse.of(result, clock.instant(), false);
  }
}
