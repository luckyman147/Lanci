package tn.lanci.identity.auth.api.support;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** The refresh token of the web apps lives in an HTTP-only, same-site cookie scoped to /api/v1/auth. */
@Component
public class RefreshCookieWriter {

  public static final String NAME = "lanci_rt";
  private static final String PATH = "/api/v1/auth";

  private final boolean secure;

  RefreshCookieWriter(@Value("${lanci.auth.cookie-secure:true}") boolean secure) {
    this.secure = secure;
  }

  public void write(HttpServletResponse response, String rawToken, Duration ttl) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie(rawToken, ttl).toString());
  }

  public void clear(HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
  }

  /** @return the cookie value, or null when the browser sent none */
  public String read(HttpServletRequest request) {
    if (request.getCookies() == null) {
      return null;
    }
    for (Cookie c : request.getCookies()) {
      if (NAME.equals(c.getName())) {
        return c.getValue();
      }
    }
    return null;
  }

  private ResponseCookie cookie(String value, Duration maxAge) {
    return ResponseCookie.from(NAME, value).httpOnly(true).secure(secure).sameSite("Strict")
        .path(PATH).maxAge(maxAge).build();
  }
}
