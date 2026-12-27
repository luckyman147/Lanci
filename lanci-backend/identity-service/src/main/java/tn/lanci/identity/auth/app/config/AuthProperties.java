package tn.lanci.identity.auth.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the auth module (prefix lanci.auth). */
@ConfigurationProperties(prefix = "lanci.auth")
public record AuthProperties(
    /** Public address of the web app; used to build the links in emails. */
    String webBaseUrl,
    /** Version of the terms users must accept at sign-up. */
    String termsCurrentVersion,
    /** The sign-in mockup shows "N attempts left", which leaks that the account exists. */
    boolean exposeAttemptsLeft,
    String issuer,
    String audience) {

  public AuthProperties {
    if (webBaseUrl == null) webBaseUrl = "http://localhost:4200";
    if (termsCurrentVersion == null) termsCurrentVersion = "2026-12";
    if (issuer == null) issuer = "https://auth.lanci.tn";
    if (audience == null) audience = "lanci-api";
  }
}
