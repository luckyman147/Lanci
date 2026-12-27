package tn.lanci.marketplace.api.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import tn.lanci.marketplace.app.limit.RateLimitProperties;
import tn.lanci.marketplace.app.limit.RateLimiter;
import tn.lanci.marketplace.app.limit.RateLimiter.Decision;
import tn.lanci.platform.error.ProblemJson;

/**
 * Limits how fast one person can use the opportunity endpoints: browsing, reading, applying, and a business's
 * changes. "One person" is the signed-in user, or the address when nobody is signed in (the gateway puts the
 * real address in X-Real-IP). Every answer says how much is left; a refused one is a 429 that says how long to wait.
 */
public class RateLimitFilter extends OncePerRequestFilter {

  private static final Pattern DETAIL = Pattern.compile("^/api/v1/opportunities/[^/]+$");
  private static final Pattern APPLY = Pattern.compile("^/api/v1/opportunities/[^/]+/applications$");
  private static final Duration WINDOW = Duration.ofMinutes(1);

  private record Policy(String name, int limit) {}

  private final RateLimiter limiter;
  private final RateLimitProperties limits;

  public RateLimitFilter(RateLimiter limiter, RateLimitProperties limits) {
    this.limiter = limiter;
    this.limits = limits;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Policy policy = policyOf(request.getMethod(), request.getRequestURI());
    if (policy == null) {
      chain.doFilter(request, response);
      return;
    }
    Decision decision = limiter.tryAcquire(policy.name() + "|" + who(request), policy.limit(), WINDOW);
    response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
    response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
    if (decision.allowed()) {
      chain.doFilter(request, response);
      return;
    }
    response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
    ProblemJson.write(response, ProblemJson.of(429, "RATE_LIMITED", "Too many requests",
        "Too many requests. Try again in " + decision.retryAfterSeconds() + " seconds.", null,
        Map.of("retryAfterSeconds", decision.retryAfterSeconds())));
  }

  private Policy policyOf(String method, String path) {
    if ("GET".equals(method) && "/api/v1/opportunities".equals(path)) {
      return new Policy("browse", limits.browse());
    }
    if ("GET".equals(method) && DETAIL.matcher(path).matches()) {
      return new Policy("detail", limits.detail());
    }
    if ("POST".equals(method) && APPLY.matcher(path).matches()) {
      return new Policy("apply", limits.apply());
    }
    boolean changes = "POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method);
    if (changes && path.startsWith("/api/v1/business/opportunities")) {
      return new Policy("write", limits.write());
    }
    return null;
  }

  private static String who(HttpServletRequest request) {
    if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
      return "user:" + token.getToken().getSubject();
    }
    String forwarded = request.getHeader("X-Real-IP");
    return "ip:" + (forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded.trim());
  }
}
