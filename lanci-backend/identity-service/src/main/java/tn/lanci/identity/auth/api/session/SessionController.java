package tn.lanci.identity.auth.api.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Clock;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.LoginRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.RefreshRequest;
import tn.lanci.identity.auth.api.dto.AuthResponses.SessionResponse;
import tn.lanci.identity.auth.api.support.ClientAppResolver;
import tn.lanci.identity.auth.api.support.RefreshCookieWriter;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.LoginCommand;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.platform.security.permission.PublicEndpoint;

/** Sign in, refresh and sign out. Web apps get the refresh token as a cookie, mobile in the body. */
@RestController
@RequestMapping("/api/v1/auth")
public class SessionController {

  private final AuthFacade auth;
  private final ClientAppResolver apps;
  private final RefreshCookieWriter cookies;
  private final Clock clock;

  SessionController(AuthFacade auth, ClientAppResolver apps, RefreshCookieWriter cookies, Clock clock) {
    this.auth = auth;
    this.apps = apps;
    this.cookies = cookies;
    this.clock = clock;
  }

  @PublicEndpoint
  @PostMapping("/login")
  public SessionResponse login(HttpServletRequest request, HttpServletResponse response,
      @Valid @RequestBody LoginRequest body) {
    ClientApp app = apps.resolve(request);
    return respond(auth.login(new LoginCommand(body.email(), body.password(), body.otp(), app)), app, response);
  }

  @PublicEndpoint
  @PostMapping("/refresh")
  public SessionResponse refresh(HttpServletRequest request, HttpServletResponse response,
      @RequestBody(required = false) @Valid RefreshRequest body) {
    ClientApp app = apps.resolve(request);
    return respond(auth.refresh(refreshToken(request, body, app), app), app, response);
  }

  @PublicEndpoint
  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(HttpServletRequest request, HttpServletResponse response,
      @RequestBody(required = false) @Valid RefreshRequest body) {
    ClientApp app = apps.resolve(request);
    auth.logout(refreshToken(request, body, app));
    cookies.clear(response);
  }

  private SessionResponse respond(SessionResult result, ClientApp app, HttpServletResponse response) {
    boolean mobile = app == ClientApp.MOBILE;
    if (!mobile && result.refreshToken() != null) {
      cookies.write(response, result.refreshToken(), result.refreshTtl());
    }
    return SessionResponse.of(result, clock.instant(), mobile);
  }

  private String refreshToken(HttpServletRequest request, RefreshRequest body, ClientApp app) {
    return app == ClientApp.MOBILE ? (body == null ? null : body.refreshToken()) : cookies.read(request);
  }
}
