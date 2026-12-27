package tn.lanci.platform.security.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.method.PrePostTemplateDefaults;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Enables @RequiresPermission("x") as a template over @PreAuthorize("hasAuthority('x')").
 * (Spring Security 6.3 name; renamed AnnotationTemplateExpressionDefaults in 6.4.)
 */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

  @Bean
  static PrePostTemplateDefaults templateDefaults() {
    return new PrePostTemplateDefaults();
  }
}
