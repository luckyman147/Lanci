package tn.lanci.identity.auth.api.config;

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
import tn.lanci.platform.error.web.ProblemSecurityHandlers;
import tn.lanci.platform.security.guard.JwtAuthorityConverter;
import tn.lanci.platform.security.guard.MfaEnforcementFilter;

/**
 * Stateless resource server for our own tokens. Authorization is deny-by-default: every controller
 * method carries @RequiresPermission, @PreAuthorize or @PublicEndpoint (an ArchUnit test checks).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

  private static final String[] PUBLIC_POSTS = {
    "/api/v1/auth/register", "/api/v1/auth/confirm-email", "/api/v1/auth/resend-confirmation",
    "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/logout",
    "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password",
    "/api/v1/auth/second-factor/login/email-code", "/api/v1/auth/second-factor/login/verify"
  };

  @Bean
  SecurityFilterChain filterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(Customizer.withDefaults())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a
            .requestMatchers(HttpMethod.POST, PUBLIC_POSTS).permitAll()
            // service-to-service: the controllers check the shared secret themselves, the proxy never routes them
            .requestMatchers(HttpMethod.GET, "/api/v1/internal/students/*/status",
                "/api/v1/internal/users/*/contact", "/api/v1/internal/settings", "/api/v1/lists/*",
                "/api/v1/auth/avatars/*").permitAll()
            .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json", "/actuator/health/**",
                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
            .anyRequest().authenticated())
        .oauth2ResourceServer(o -> o
            .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(new JwtAuthorityConverter()))
            .authenticationEntryPoint(ProblemSecurityHandlers.entryPoint()))
        .exceptionHandling(e -> e
            .authenticationEntryPoint(ProblemSecurityHandlers.entryPoint())
            .accessDeniedHandler(ProblemSecurityHandlers.accessDenied()))
        .addFilterAfter(new MfaEnforcementFilter(List.of("/api/v1/auth/totp/")),
            BearerTokenAuthenticationFilter.class);
    return http.build();
  }
}
