package tn.lanci.identity.auth.infra.security.jwt;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tn.lanci.identity.auth.app.config.AuthProperties;

/** Identity-service validates its own tokens with the same public key it publishes. */
@Configuration
public class JwtDecoderConfig {

  @Bean
  JwtDecoder jwtDecoder(JwtKeys keys, AuthProperties props, Clock clock) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ofSeconds(5));
    timestamps.setClock(clock);
    OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience().contains(props.audience())
        ? OAuth2TokenValidatorResult.success()
        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong audience", null));
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(
        timestamps, new JwtIssuerValidator(props.issuer()), audience)));
    return decoder;
  }
}
