package tn.lanci.identity.auth.app.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.lanci.identity.auth.domain.access.AccessPolicy;
import tn.lanci.identity.auth.domain.credential.LockoutPolicy;
import tn.lanci.identity.auth.domain.credential.PasswordPolicy;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;

/** Wires the framework-free domain policies as beans. */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class AuthBeans {

  @Bean
  RoleConflictPolicy roleConflictPolicy() {
    return RoleConflictPolicy.DEFAULT;
  }

  @Bean
  AccessPolicy accessPolicy(RoleConflictPolicy conflicts) {
    return new AccessPolicy(conflicts);
  }

  @Bean
  PasswordPolicy passwordPolicy() {
    return PasswordPolicy.DEFAULT;
  }

  @Bean
  LockoutPolicy lockoutPolicy() {
    return LockoutPolicy.DEFAULT;
  }
}
