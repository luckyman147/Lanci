package tn.lanci.marketplace.infra.config;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestClient;
import tn.lanci.marketplace.app.limit.RateLimitProperties;

/** Wires the settings, the token check (keys fetched from identity-service) and the HTTP client. */
@Configuration
@EnableConfigurationProperties({MarketProperties.class, RateLimitProperties.class})
public class MarketBeans {

  /** Tests replace this bean with a decoder for a key pair they hold. */
  @Bean
  @Profile("!test-keys")
  JwtDecoder jwtDecoder(MarketProperties props, Clock clock) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(props.jwksUri()).build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ofSeconds(5));
    timestamps.setClock(clock);
    OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience().contains(props.audience())
        ? OAuth2TokenValidatorResult.success()
        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong audience", null));
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(
        timestamps, new JwtIssuerValidator(props.issuer()), audience)));
    return decoder;
  }

  @Bean
  public RestClient identityClient(MarketProperties props) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(2));
    factory.setReadTimeout(Duration.ofSeconds(5));
    return RestClient.builder().baseUrl(props.identityBaseUrl()).requestFactory(factory).build();
  }
}
