package tn.lanci.identity.auth.api.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.ChallengeRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.CodeRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.DisableSecondFactorRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.EmailCodeRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.MethodRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.SecondFactorVerifyRequest;
import tn.lanci.identity.auth.api.dto.AuthResponses.SessionResponse;
import tn.lanci.identity.auth.api.support.ClientAppResolver;
import tn.lanci.identity.auth.api.support.RefreshCookieWriter;
import tn.lanci.identity.auth.app.AuthModels.EmailCodeSent;
import tn.lanci.identity.auth.app.AuthModels.SecondFactorView;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.TotpSetup;
import tn.lanci.identity.auth.app.secondfactor.SecondFactorLogin;
import tn.lanci.identity.auth.app.secondfactor.SecondFactorSettings;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge.Purpose;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.platform.security.permission.PublicEndpoint;

/**
 * Second verification step of students and businesses (opt-in). The sign-in part (/login/...) is public and
 * works with the challenge token the password step returned; the settings part needs a signed-in student or business.
 */
@RestController
@RequestMapping("/api/v1/auth/second-factor")
public class SecondFactorController {

  private static final String SELF_SERVICE = "hasAnyRole('STUDENT','BUSINESS')";

  private final SecondFactorLogin login;
  private final SecondFactorSettings settings;
  private final ClientAppResolver apps;
  private final RefreshCookieWriter cookies;
  private final Clock clock;

  SecondFactorController(SecondFactorLogin login, SecondFactorSettings settings, ClientAppResolver apps,
      RefreshCookieWriter cookies, Clock clock) {
    this.login = login;
    this.settings = settings;
    this.apps = apps;
    this.cookies = cookies;
    this.clock = clock;
  }

  // ---- at sign-in ----

  @PublicEndpoint
  @PostMapping("/login/email-code")
  public EmailCodeSent sendLoginCode(@Valid @RequestBody ChallengeRequest body) {
    return login.sendEmailCode(body.challengeToken());
  }

  @PublicEndpoint
  @PostMapping("/login/verify")
  public SessionResponse verify(HttpServletRequest request, HttpServletResponse response,
      @Valid @RequestBody SecondFactorVerifyRequest body) {
    ClientApp app = apps.resolve(request);
    SessionResult result = login.verify(body.challengeToken(), body.method(), body.code(), app);
    boolean mobile = app == ClientApp.MOBILE;
    if (!mobile && result.refreshToken() != null) {
      cookies.write(response, result.refreshToken(), result.refreshTtl());
    }
    return SessionResponse.of(result, clock.instant(), mobile);
  }

  // ---- account settings ----

  @GetMapping
  @PreAuthorize(SELF_SERVICE)
  public SecondFactorView status(@AuthenticationPrincipal Jwt jwt) {
    return settings.view(id(jwt));
  }

  @PostMapping("/totp/setup")
  @PreAuthorize(SELF_SERVICE)
  public TotpSetup startTotp(@AuthenticationPrincipal Jwt jwt) {
    return settings.startTotp(id(jwt));
  }

  @PostMapping("/totp/confirm")
  @PreAuthorize(SELF_SERVICE)
  public SecondFactorView confirmTotp(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CodeRequest body) {
    return settings.confirmTotp(id(jwt), body.code());
  }

  @PostMapping("/email/send")
  @PreAuthorize(SELF_SERVICE)
  public EmailCodeSent sendCode(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EmailCodeRequest body) {
    Purpose purpose = switch (body.purpose()) {
      case "ENABLE" -> Purpose.ENABLE_EMAIL;
      case "DISABLE" -> Purpose.DISABLE;
      default -> throw new AuthException(AuthError.VALIDATION_FAILED, "purpose must be ENABLE or DISABLE");
    };
    return settings.sendEmailCode(id(jwt), purpose);
  }

  @PostMapping("/email/enable")
  @PreAuthorize(SELF_SERVICE)
  public SecondFactorView enableEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CodeRequest body) {
    return settings.enableEmail(id(jwt), body.code());
  }

  @PutMapping("/method")
  @PreAuthorize(SELF_SERVICE)
  public SecondFactorView setMethod(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MethodRequest body) {
    return settings.setMethod(id(jwt), body.method());
  }

  @PostMapping("/disable")
  @PreAuthorize(SELF_SERVICE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void disable(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DisableSecondFactorRequest body) {
    settings.disable(id(jwt), body.password(), body.method(), body.code());
  }

  private static UUID id(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
