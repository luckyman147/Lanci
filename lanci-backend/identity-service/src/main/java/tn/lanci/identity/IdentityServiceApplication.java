package tn.lanci.identity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** identity-service: sign-up, sign-in, roles and permissions and student verification. */
@SpringBootApplication(scanBasePackages = {"tn.lanci.identity", "tn.lanci.platform"})
public class IdentityServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(IdentityServiceApplication.class, args);
  }
}
