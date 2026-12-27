package tn.lanci.platform.security.guard;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.lanci.platform.error.ProblemJson;

/**
 * A token that carries a staff role but mfa=false (an enrolment token) may only call the exempt
 * paths (TOTP enrolment). Everything else is refused.
 */
public class MfaEnforcementFilter extends OncePerRequestFilter {

  public static final Set<String> STAFF_ROLES =
      Set.of("REVIEWER", "SUPPORT", "ADMIN", "SUPER_ADMIN");

  private final List<String> exemptPrefixes;

  public MfaEnforcementFilter(List<String> exemptPrefixes) {
    this.exemptPrefixes = exemptPrefixes;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken jwtAuth && isStaffWithoutMfa(jwtAuth)) {
      String path = request.getRequestURI();
      boolean exempt = exemptPrefixes.stream().anyMatch(path::startsWith);
      if (!exempt) {
        ProblemJson.write(
            response,
            ProblemJson.of(
                403,
                "MFA_REQUIRED",
                "A second security step is required",
                "Sign in again with your authenticator code.",
                null,
                Map.of()));
        return;
      }
    }
    chain.doFilter(request, response);
  }

  private static boolean isStaffWithoutMfa(JwtAuthenticationToken auth) {
    List<String> roles = auth.getToken().getClaimAsStringList("roles");
    boolean staff = roles != null && roles.stream().anyMatch(STAFF_ROLES::contains);
    return staff && !Boolean.TRUE.equals(auth.getToken().getClaim("mfa"));
  }
}
