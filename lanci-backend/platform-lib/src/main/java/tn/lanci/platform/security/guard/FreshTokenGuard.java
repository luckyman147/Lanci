package tn.lanci.platform.security.guard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import tn.lanci.platform.error.ApiProblemException;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/**
 * Step-up for sensitive permissions: the token must have mfa=true and have been issued at most 5
 * minutes ago, otherwise 403 REAUTH_REQUIRED (the client refreshes once and retries). Runs only for
 * callers who already hold the permission, so a caller without it still gets a plain 403.
 */
@Component
public class FreshTokenGuard implements HandlerInterceptor {

  public static final Duration MAX_AGE = Duration.ofMinutes(5);

  private final Clock clock;

  public FreshTokenGuard(Clock clock) {
    this.clock = clock;
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)) {
      return true;
    }
    RequiresPermission required = method.getMethodAnnotation(RequiresPermission.class);
    if (required == null || !Permissions.SENSITIVE.contains(required.value())) {
      return true;
    }
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwtAuth)
        || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals(required.value()))) {
      return true;
    }
    boolean mfa = Boolean.TRUE.equals(jwtAuth.getToken().getClaim("mfa"));
    var issuedAt = jwtAuth.getToken().getIssuedAt();
    boolean fresh = issuedAt != null && issuedAt.plus(MAX_AGE).isAfter(clock.instant());
    if (!mfa || !fresh) {
      throw new ApiProblemException(
          403,
          "REAUTH_REQUIRED",
          "Please confirm your session",
          "This action needs a recently issued token. Refresh your session and try again.",
          null,
          Map.of());
    }
    return true;
  }
}
