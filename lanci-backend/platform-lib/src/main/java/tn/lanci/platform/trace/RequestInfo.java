package tn.lanci.platform.trace;

import jakarta.servlet.http.HttpServletRequest;

/**
 * What the response format needs to know about the request being served on this thread: when it started (for the
 * response time), which path it asked for, and whether the caller asked for the old bare bodies. Set by
 * {@link TraceIdFilter} before anything else runs, so security filters can use it too.
 */
public final class RequestInfo {

  /** {@code X-Response-Format: raw} gives the bodies the API had before the envelope (a migration path). */
  public static final String FORMAT_HEADER = "X-Response-Format";

  /** Machine-to-machine calls between services; their contract is the bare body. */
  public static final String INTERNAL_PREFIX = "/api/v1/internal/";

  private record State(long startNanos, String path, boolean raw) {}

  private static final ThreadLocal<State> CURRENT = new ThreadLocal<>();

  private RequestInfo() {}

  static void begin(HttpServletRequest request) {
    CURRENT.set(new State(System.nanoTime(), request.getRequestURI(),
        "raw".equalsIgnoreCase(request.getHeader(FORMAT_HEADER))));
  }

  static void end() {
    CURRENT.remove();
  }

  /** Milliseconds since the request reached this service. */
  public static long durationMs() {
    State s = CURRENT.get();
    return s == null ? 0 : Math.max(0, (System.nanoTime() - s.startNanos) / 1_000_000);
  }

  public static String path() {
    State s = CURRENT.get();
    return s == null ? null : s.path;
  }

  /** The caller asked for the bare body. */
  public static boolean raw() {
    State s = CURRENT.get();
    return s != null && s.raw;
  }

  /** A service-to-service call: always the bare body. */
  public static boolean internal() {
    String path = path();
    return path != null && path.startsWith(INTERNAL_PREFIX);
  }
}
