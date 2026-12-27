package tn.lanci.marketplace.api.config;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import tn.lanci.marketplace.api.ratelimit.RateLimitFilter;
import tn.lanci.marketplace.app.limit.RateLimitProperties;
import tn.lanci.marketplace.app.limit.RateLimiter;
import tn.lanci.platform.error.web.ProblemSecurityHandlers;
import tn.lanci.platform.security.guard.JwtAuthorityConverter;
import tn.lanci.platform.security.guard.MfaEnforcementFilter;

/**
 * Stateless resource server for tokens issued by identity-service. Deny by default: every controller method
 * declares its permission or is explicitly public (an ArchUnit test checks).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

  @Bean
  SecurityFilterChain filterChain(HttpSecurity http, JwtDecoder decoder, RateLimiter limiter,
      RateLimitProperties limits) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a
            .requestMatchers(HttpMethod.GET, "/api/v1/opportunities", "/api/v1/portfolio/images/*",
                "/actuator/health/**").permitAll()
            .anyRequest().authenticated())
        .oauth2ResourceServer(o -> o
            .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(new JwtAuthorityConverter()))
            .authenticationEntryPoint(ProblemSecurityHandlers.entryPoint()))
        .exceptionHandling(e -> e
            .authenticationEntryPoint(ProblemSecurityHandlers.entryPoint())
            .accessDeniedHandler(ProblemSecurityHandlers.accessDenied()))
        .addFilterAfter(new MfaEnforcementFilter(List.of()), BearerTokenAuthenticationFilter.class)
        // after the token is read, so a signed-in user is counted as themselves and a visitor by address
        .addFilterAfter(new RateLimitFilter(limiter, limits), BearerTokenAuthenticationFilter.class);
    return http.build();
  }
}
