package tn.lanci.platform.error.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tn.lanci.platform.error.ProblemJson;

/** 401 and 403 produced by the security filters, in the same problem+json format. */
public final class ProblemSecurityHandlers {

  private ProblemSecurityHandlers() {}

  public static AuthenticationEntryPoint entryPoint() {
    return (HttpServletRequest req, HttpServletResponse res, AuthenticationException ex) ->
        ProblemJson.write(
            res,
            ProblemJson.of(
                401, "UNAUTHENTICATED", "Sign in required", "Missing or invalid token.", null, null));
  }

  public static AccessDeniedHandler accessDenied() {
    return (HttpServletRequest req, HttpServletResponse res, AccessDeniedException ex) ->
        ProblemJson.write(
            res,
            ProblemJson.of(403, "FORBIDDEN", "You are not allowed to do this", null, null, null));
  }
}
