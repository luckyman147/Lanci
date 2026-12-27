package tn.lanci.identity.verification.infra.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.lanci.identity.verification.app.config.VerificationProperties;

/** Wires the verification module: its settings and its own keys. */
@Configuration
@EnableConfigurationProperties(VerificationProperties.class)
public class VerificationBeans {

  @Bean
  VerificationKeys verificationKeys(
      @Value("${lanci.verification.master-key:}") String master,
      @Value("${lanci.verification.cin-pepper:}") String pepper,
      @Value("${lanci.verification.key-id:v1}") String keyId) {
    return VerificationKeys.of(master, pepper, keyId);
  }
}
