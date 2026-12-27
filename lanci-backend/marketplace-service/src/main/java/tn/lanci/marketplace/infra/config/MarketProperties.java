package tn.lanci.marketplace.infra.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of marketplace-service (prefix lanci.marketplace). */
@ConfigurationProperties(prefix = "lanci.marketplace")
public record MarketProperties(
    /** Where identity-service answers (its address inside the platform, not the public door). */
    String identityBaseUrl,
    /** Shared secret for the internal "is this student verified" call. */
    String internalToken,
    /** Public keys of identity-service: tokens are checked here, never trusted blindly. */
    String jwksUri,
    String issuer,
    String audience,
    /** Folder of portfolio image files (development and single-server use). */
    String portfolioPath) {

  public MarketProperties {
    if (identityBaseUrl == null || identityBaseUrl.isBlank()) identityBaseUrl = "http://localhost:8081";
    if (internalToken == null) internalToken = "";
    if (jwksUri == null || jwksUri.isBlank()) jwksUri = identityBaseUrl + "/.well-known/jwks.json";
    if (issuer == null || issuer.isBlank()) issuer = "https://auth.lanci.tn";
    if (audience == null || audience.isBlank()) audience = "lanci-api";
    if (portfolioPath == null || portfolioPath.isBlank()) portfolioPath = "./data/portfolio-images";
  }
}
