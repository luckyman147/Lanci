package tn.lanci.identity.auth.api.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.domain.session.ClientApp;

/**
 * Reads the X-LANCI-App header (web, backoffice, mobile). It selects session lifetimes only; the
 * real boundary is the roles and mfa claim every service checks. A custom header also stops
 * cross-site form posts to the cookie endpoints, because a browser cannot add it without CORS.
 */
@Component
public class ClientAppResolver {

  public static final String HEADER = "X-LANCI-App";

  public ClientApp resolve(HttpServletRequest request) {
    return ClientApp.parse(request.getHeader(HEADER));
  }
}
